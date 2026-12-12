import crypto from "node:crypto";
import cors from "cors";
import express, { type Express, type NextFunction, type Request, type Response, type Router } from "express";
import helmet from "helmet";
import { type GoogleIdTokenVerifier, UnconfiguredGoogleVerifier } from "./auth/googleVerifier";
import { createAuthRouter, createUsersRouter } from "./auth/routes";
import { SqliteAuthStore } from "./auth/sqliteStore";
import type { AuthStore } from "./auth/store";
import type { AppConfig } from "./config/env";
import { createErrorHandler, notFoundHandler, type RequestWithId } from "./core/errors";
import { createHealthRouter } from "./core/health";
import { createStructuredLogger, requestRouteForLog, type StructuredLogger } from "./core/logger";

export type AllowedMountPrefix = "/api/v1/places" | "/api/v1/community" | "/api/v1/ai" | "/api/v1/assets";
const ALLOWED_PREFIXES: ReadonlySet<string> = new Set<AllowedMountPrefix>([
  "/api/v1/places",
  "/api/v1/community",
  "/api/v1/ai",
  "/api/v1/assets",
]);

export interface CreateAppOptions {
  config: AppConfig;
  authStore?: AuthStore;
  googleVerifier?: GoogleIdTokenVerifier;
  logger?: StructuredLogger;
  routers?: Partial<Record<AllowedMountPrefix, Router>>;
  onRecoveryTokenIssued?: (email: string, rawToken: string) => void;
  onAccountDeleted?: (userId: string) => Promise<void> | void;
}

export interface JulangAppBundle {
  app: Express;
  authStore: AuthStore;
  logger: StructuredLogger;
  mountedModules: readonly string[];
}

export function createApp(options: CreateAppOptions): JulangAppBundle {
  const { config } = options;
  if (!options.authStore && config.nodeEnv !== "test") {
    throw new Error("An explicit durable AuthStore is required outside isolated tests");
  }
  const authStore = options.authStore ?? new SqliteAuthStore(":memory:");
  const logger = options.logger ?? createStructuredLogger();
  const googleVerifier = options.googleVerifier ?? new UnconfiguredGoogleVerifier();

  const app = express();
  app.disable("x-powered-by");
  app.use((_req, res, next) => { res.setHeader("Cache-Control", "no-store"); next(); });
  if (config.trustProxyHops > 0) app.set("trust proxy", config.trustProxyHops);

  app.use(helmet({
    contentSecurityPolicy: { directives: { defaultSrc: ["'none'"], frameAncestors: ["'none'"] } },
    crossOriginResourcePolicy: { policy: "same-site" },
  }));

  const allowedOrigins = new Set(config.corsAllowedOrigins);
  app.use(cors({
    origin(origin, callback) {
      // Non-browser native clients (no Origin header) are permitted; browser origins must match allowlist.
      if (!origin || allowedOrigins.has(origin)) { callback(null, true); return; }
      callback(new Error("CORS_ORIGIN_DENIED"));
    },
    credentials: true,
    methods: ["GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"],
    allowedHeaders: ["Content-Type", "Authorization", "Idempotency-Key", "X-Request-Id"],
  }));

  app.use((req: Request, res: Response, next: NextFunction) => {
    const incomingId = req.header("X-Request-Id")?.trim();
    const requestId = incomingId && /^[A-Za-z0-9_.:-]{4,64}$/.test(incomingId) ? incomingId : crypto.randomUUID();
    (req as RequestWithId).requestId = requestId;
    res.setHeader("X-Request-Id", requestId);
    const start = Date.now();
    res.on("finish", () => {
      logger.info("http_request", {
        requestId,
        method: req.method,
        path: requestRouteForLog(req),
        status: res.statusCode,
        durationMs: Date.now() - start,
        authorization: req.header("Authorization") ? "present" : "absent",
      });
    });
    next();
  });

  app.use(express.json({ limit: config.bodyLimit }));

  const mountedModules: AllowedMountPrefix[] = [];
  app.use(createHealthRouter({ isReady: () => true, mountedModules: () => mountedModules }));
  app.use("/api/v1/auth", createAuthRouter({ config, store: authStore, googleVerifier, logger, onRecoveryTokenIssued: options.onRecoveryTokenIssued }));
  app.use("/api/v1/users", createUsersRouter({ config, store: authStore, logger, onAccountDeleted: options.onAccountDeleted }));

  for (const [prefix, router] of Object.entries(options.routers ?? {})) {
    if (!router) continue;
    if (!ALLOWED_PREFIXES.has(prefix)) throw new Error(`Disallowed module mountPrefix: ${prefix}`);
    mountedModules.push(prefix as AllowedMountPrefix);
    app.use(prefix, router);
  }

  app.use(notFoundHandler);
  app.use(createErrorHandler(logger));
  return { app, authStore, logger, mountedModules };
}

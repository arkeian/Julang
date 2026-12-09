import { isAbsolute, resolve } from 'node:path';

export interface AppConfig {
  port: number;
  nodeEnv: "development" | "test" | "production";
  jwtSecret: string;
  jwtIssuer: string;
  jwtAudience: string;
  corsAllowedOrigins: string[];
  accessTokenTtlSec: number;
  refreshTokenTtlSec: number;
  googleClientId: string | null;
  bodyLimit: string;
  rateLimitWindowMs: number;
  rateLimitMaxIp: number;
  rateLimitMaxAccount: number;
  trustProxyHops: number;
  geminiApiKey: string | null;
  geminiModel: string;
  llmBaseUrl: string | null;
  llmApiKey: string | null;
  llmModel: string;
}

const PLACEHOLDER_PATTERNS = [
  /^replace/i,
  /^change[_-]?me/i,
  /^changeme/i,
  /^secret/i,
  /^default/i,
  /^placeholder/i,
  /^example/i,
  /^your[_-]?secret/i,
  /^dev[_-]?secret/i,
  /^test[_-]?secret/i,
  /^jwt[_-]?secret/i,
  /^(.)\1+$/,
];

export class ConfigValidationError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "ConfigValidationError";
  }
}

/** Durable server startup only; createApp's isolated test fixtures need no file. */
export function loadAuthDatabasePath(env: Record<string,string|undefined> = process.env): string {
  const configured=env.AUTH_DATABASE_PATH?.trim();
  if(!configured){
    if(env.NODE_ENV?.trim()==='production')throw new ConfigValidationError('AUTH_DATABASE_PATH is required for production');
    return resolve('var/auth.sqlite');
  }
  if(!isAbsolute(configured))throw new ConfigValidationError('AUTH_DATABASE_PATH must be an absolute private file path');
  return configured;
}

function requireNonEmptyEnv(
  env: Record<string, string | undefined>,
  key: string
): string {
  const value = env[key]?.trim();
  if (!value) {
    throw new ConfigValidationError(`Missing required environment variable: ${key}`);
  }
  return value;
}

function validateJwtSecret(rawSecret: string | undefined): string {
  const secret = rawSecret?.trim() ?? "";
  if (!secret) {
    throw new ConfigValidationError("Missing required environment variable: JWT_SECRET");
  }
  const byteLength = Buffer.byteLength(secret, "utf8");
  if (byteLength < 32) {
    throw new ConfigValidationError(
      `JWT_SECRET must be at least 32 UTF-8 bytes (received ${byteLength})`
    );
  }
  for (const pattern of PLACEHOLDER_PATTERNS) {
    if (pattern.test(secret)) {
      throw new ConfigValidationError(
        "JWT_SECRET must not be a placeholder or low-entropy repeated value"
      );
    }
  }
  const uniqueChars = new Set(secret).size;
  if (uniqueChars < 8) {
    throw new ConfigValidationError(
      "JWT_SECRET has insufficient character diversity"
    );
  }
  return secret;
}

function parsePositiveInt(
  env: Record<string, string | undefined>,
  key: string,
  fallback: number,
  min: number,
  max: number
): number {
  const raw = env[key]?.trim();
  if (!raw) {
    return fallback;
  }
  if (!/^\d+$/.test(raw)) {
    throw new ConfigValidationError(`${key} must be a positive integer`);
  }
  const parsed = Number.parseInt(raw, 10);
  if (parsed < min || parsed > max) {
    throw new ConfigValidationError(`${key} must be between ${min} and ${max}`);
  }
  return parsed;
}

function parseCorsOrigins(raw: string | undefined): string[] {
  const value = raw?.trim() ?? "";
  if (!value) {
    throw new ConfigValidationError(
      "Missing required environment variable: CORS_ALLOWED_ORIGINS"
    );
  }
  const origins = value
    .split(",")
    .map((o) => o.trim())
    .filter((o) => o.length > 0);

  if (origins.length === 0) {
    throw new ConfigValidationError("CORS_ALLOWED_ORIGINS must contain at least one origin");
  }
  for (const origin of origins) {
    if (origin === "*") {
      throw new ConfigValidationError(
        "CORS_ALLOWED_ORIGINS must not contain wildcard '*' when credentials are enabled"
      );
    }
    let url: URL;
    try {
      url = new URL(origin);
    } catch {
      throw new ConfigValidationError(`Invalid origin in CORS_ALLOWED_ORIGINS: ${origin}`);
    }
    if (url.protocol !== "https:" && url.protocol !== "http:") {
      throw new ConfigValidationError(`Unsupported origin protocol in CORS_ALLOWED_ORIGINS: ${origin}`);
    }
  }
  return origins;
}

export function loadConfig(
  env: Record<string, string | undefined> = process.env
): AppConfig {
  const rawNodeEnv = (env.NODE_ENV?.trim() || "development") as AppConfig["nodeEnv"];
  if (rawNodeEnv !== "development" && rawNodeEnv !== "test" && rawNodeEnv !== "production") {
    throw new ConfigValidationError(`Invalid NODE_ENV: ${rawNodeEnv}`);
  }

  const jwtSecret = validateJwtSecret(env.JWT_SECRET);
  const jwtIssuer = requireNonEmptyEnv(env, "JWT_ISSUER");
  const jwtAudience = requireNonEmptyEnv(env, "JWT_AUDIENCE");
  const corsAllowedOrigins = parseCorsOrigins(env.CORS_ALLOWED_ORIGINS);

  const port = parsePositiveInt(env, "PORT", 8080, 0, 65535);
  const accessTokenTtlSec = parsePositiveInt(env, "ACCESS_TOKEN_TTL_SEC", 900, 60, 86400);
  const refreshTokenTtlSec = parsePositiveInt(
    env,
    "REFRESH_TOKEN_TTL_SEC",
    2592000,
    300,
    7776000
  );
  const rateLimitWindowMs = parsePositiveInt(
    env,
    "RATE_LIMIT_WINDOW_MS",
    60000,
    1000,
    3600000
  );
  const rateLimitMaxIp = parsePositiveInt(env, "RATE_LIMIT_MAX_IP", 60, 1, 10000);
  const rateLimitMaxAccount = parsePositiveInt(env, "RATE_LIMIT_MAX_ACCOUNT", 30, 1, 10000);
  const trustProxyHops = parsePositiveInt(env, "TRUST_PROXY_HOPS", 0, 0, 5);

  const googleClientId = env.GOOGLE_CLIENT_ID?.trim() || null;
  const geminiApiKey = env.GEMINI_API_KEY?.trim() || null;
  const geminiModel = env.GEMINI_MODEL?.trim() || "gemini-2.5-flash";
  const llmBaseUrl = env.LLM_BASE_URL?.trim()?.replace(/\/+$/, "") || null;
  const llmApiKey = env.LLM_API_KEY?.trim() || null;
  const llmModel = env.LLM_MODEL?.trim() || "gpt-4o-mini";

  return Object.freeze({
    port,
    nodeEnv: rawNodeEnv,
    jwtSecret,
    jwtIssuer,
    jwtAudience,
    corsAllowedOrigins: Object.freeze([...corsAllowedOrigins]) as unknown as string[],
    accessTokenTtlSec,
    refreshTokenTtlSec,
    googleClientId,
    bodyLimit: "64kb",
    rateLimitWindowMs,
    rateLimitMaxIp,
    rateLimitMaxAccount,
    trustProxyHops,
    geminiApiKey,
    geminiModel,
    llmBaseUrl,
    llmApiKey,
    llmModel,
  });
}

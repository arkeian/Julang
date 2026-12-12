import { isAbsolute, resolve } from "node:path";

export const DEFAULT_COMMUNITY_MEDIA_LIMITS = Object.freeze({
  maxOwnerBytes: 20 * 1024 * 1024,
  maxTotalBytes: 256 * 1024 * 1024,
});

export interface CommunityMediaLimits {
  maxOwnerBytes: number;
  maxTotalBytes: number;
}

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
  communityMediaMaxOwnerBytes: number;
  communityMediaMaxTotalBytes: number;
}

const PLACEHOLDER_PATTERNS = [
  /^(replace|change[_-]?me|changeme|secret|default|placeholder|example|your[_-]?secret|dev[_-]?secret|test[_-]?secret|jwt[_-]?secret)/i,
  /^(.)\1+$/,
];

export class ConfigValidationError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "ConfigValidationError";
  }
}

/** Durable server startup only; createApp's isolated test fixtures need no file. */
export function loadAuthDatabasePath(env: Record<string, string | undefined> = process.env): string {
  const configured = env.AUTH_DATABASE_PATH?.trim();
  if (!configured) {
    if (env.NODE_ENV?.trim() === "production") {
      throw new ConfigValidationError("AUTH_DATABASE_PATH is required for production");
    }
    return resolve("var/auth.sqlite");
  }
  if (!isAbsolute(configured)) {
    throw new ConfigValidationError("AUTH_DATABASE_PATH must be an absolute private file path");
  }
  return configured;
}

function requireEnv(env: Record<string, string | undefined>, key: string): string {
  const value = env[key]?.trim();
  if (!value) throw new ConfigValidationError(`Missing required environment variable: ${key}`);
  return value;
}

function validateJwtSecret(rawSecret: string | undefined): string {
  const secret = rawSecret?.trim() ?? "";
  if (!secret) throw new ConfigValidationError("Missing required environment variable: JWT_SECRET");
  const byteLength = Buffer.byteLength(secret, "utf8");
  if (byteLength < 32) {
    throw new ConfigValidationError(`JWT_SECRET must be at least 32 UTF-8 bytes (received ${byteLength})`);
  }
  if (PLACEHOLDER_PATTERNS.some((p) => p.test(secret))) {
    throw new ConfigValidationError("JWT_SECRET must not be a placeholder or low-entropy repeated value");
  }
  if (new Set(secret).size < 8) {
    throw new ConfigValidationError("JWT_SECRET has insufficient character diversity");
  }
  return secret;
}

function parseIntEnv(
  env: Record<string, string | undefined>,
  key: string,
  fallback: number,
  min: number,
  max: number
): number {
  const raw = env[key]?.trim();
  if (!raw) return fallback;
  if (!/^\d+$/.test(raw)) throw new ConfigValidationError(`${key} must be a positive integer`);
  const parsed = Number.parseInt(raw, 10);
  if (parsed < min || parsed > max) throw new ConfigValidationError(`${key} must be between ${min} and ${max}`);
  return parsed;
}

function parseCorsOrigins(raw: string | undefined): string[] {
  const value = raw?.trim() ?? "";
  if (!value) throw new ConfigValidationError("Missing required environment variable: CORS_ALLOWED_ORIGINS");
  const origins = value.split(",").map((o) => o.trim()).filter(Boolean);
  if (origins.length === 0) throw new ConfigValidationError("CORS_ALLOWED_ORIGINS must contain at least one origin");
  for (const origin of origins) {
    if (origin === "*") {
      throw new ConfigValidationError("CORS_ALLOWED_ORIGINS must not contain wildcard '*' when credentials are enabled");
    }
    let url: URL;
    try { url = new URL(origin); }
    catch { throw new ConfigValidationError(`Invalid origin in CORS_ALLOWED_ORIGINS: ${origin}`); }
    if (url.protocol !== "https:" && url.protocol !== "http:") {
      throw new ConfigValidationError(`Unsupported origin protocol in CORS_ALLOWED_ORIGINS: ${origin}`);
    }
  }
  return origins;
}

function isPrivateOrInternalHost(hostname: string): boolean {
  const h = hostname.toLowerCase().replace(/^\[|\]$/g, "");
  if (
    h === "localhost" || h === "0.0.0.0" || h === "::1" || h === "::" ||
    h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal") ||
    h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("::ffff:")
  ) return true;
  const ipv4 = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(h);
  if (!ipv4) return false;
  const [a, b] = [Number(ipv4[1]), Number(ipv4[2])];
  return a === 0 || a === 10 || a === 127 || (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168);
}

function parseLlmBaseUrl(raw: string | undefined, nodeEnv: AppConfig["nodeEnv"]): string | null {
  if (!raw?.trim()) return null;
  let url: URL;
  try { url = new URL(raw.trim()); }
  catch { throw new ConfigValidationError("LLM_BASE_URL must be a valid HTTPS URL"); }
  const localHttp = nodeEnv !== "production" && url.protocol === "http:" &&
    ["localhost", "127.0.0.1", "[::1]"].includes(url.hostname);
  if ((url.protocol !== "https:" && !localHttp) || url.username || url.password || url.search || url.hash) {
    throw new ConfigValidationError("LLM_BASE_URL requires HTTPS without credentials, query, or fragment; local HTTP is development/test only");
  }
  if (nodeEnv === "production" && isPrivateOrInternalHost(url.hostname)) {
    throw new ConfigValidationError("LLM_BASE_URL must not target loopback, link-local, or private/internal hosts in production");
  }
  return url.href.replace(/\/+$/, "");
}

export function loadConfig(env: Record<string, string | undefined> = process.env): AppConfig {
  const nodeEnv = (env.NODE_ENV?.trim() || "development") as AppConfig["nodeEnv"];
  if (nodeEnv !== "development" && nodeEnv !== "test" && nodeEnv !== "production") {
    throw new ConfigValidationError(`Invalid NODE_ENV: ${nodeEnv}`);
  }
  const communityMediaMaxOwnerBytes = parseIntEnv(env, "COMMUNITY_MEDIA_MAX_OWNER_BYTES", DEFAULT_COMMUNITY_MEDIA_LIMITS.maxOwnerBytes, 1, 1024 * 1024 * 1024);
  const communityMediaMaxTotalBytes = parseIntEnv(env, "COMMUNITY_MEDIA_MAX_TOTAL_BYTES", DEFAULT_COMMUNITY_MEDIA_LIMITS.maxTotalBytes, 1, 16 * 1024 * 1024 * 1024);
  if (communityMediaMaxOwnerBytes > communityMediaMaxTotalBytes) {
    throw new ConfigValidationError("COMMUNITY_MEDIA_MAX_OWNER_BYTES must not exceed COMMUNITY_MEDIA_MAX_TOTAL_BYTES");
  }
  return Object.freeze({
    port: parseIntEnv(env, "PORT", 8080, 0, 65535),
    nodeEnv,
    jwtSecret: validateJwtSecret(env.JWT_SECRET),
    jwtIssuer: requireEnv(env, "JWT_ISSUER"),
    jwtAudience: requireEnv(env, "JWT_AUDIENCE"),
    corsAllowedOrigins: Object.freeze([...parseCorsOrigins(env.CORS_ALLOWED_ORIGINS)]) as unknown as string[],
    accessTokenTtlSec: parseIntEnv(env, "ACCESS_TOKEN_TTL_SEC", 900, 60, 86400),
    refreshTokenTtlSec: parseIntEnv(env, "REFRESH_TOKEN_TTL_SEC", 2592000, 300, 7776000),
    googleClientId: env.GOOGLE_CLIENT_ID?.trim() || null,
    bodyLimit: "64kb",
    rateLimitWindowMs: parseIntEnv(env, "RATE_LIMIT_WINDOW_MS", 60000, 1000, 3600000),
    rateLimitMaxIp: parseIntEnv(env, "RATE_LIMIT_MAX_IP", 60, 1, 10000),
    rateLimitMaxAccount: parseIntEnv(env, "RATE_LIMIT_MAX_ACCOUNT", 30, 1, 10000),
    trustProxyHops: parseIntEnv(env, "TRUST_PROXY_HOPS", 0, 0, 5),
    geminiApiKey: env.GEMINI_API_KEY?.trim() || null,
    geminiModel: env.GEMINI_MODEL?.trim() || "gemini-2.5-flash",
    llmBaseUrl: parseLlmBaseUrl(env.LLM_BASE_URL, nodeEnv),
    llmApiKey: env.LLM_API_KEY?.trim() || null,
    llmModel: env.LLM_MODEL?.trim() || "gpt-4o-mini",
    communityMediaMaxOwnerBytes,
    communityMediaMaxTotalBytes,
  });
}

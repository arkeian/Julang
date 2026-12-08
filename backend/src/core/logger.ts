import type { Request } from "express";

/** Log only server-defined templates; raw paths, queries and parameter values can be private. */
export function requestRouteForLog(req: Request): string {
  return typeof req.route?.path === "string" ? req.route.path : "[unmatched]";
}

const SENSITIVE_KEY_PATTERN =
  /^(authorization|password|passwordhash|token|accesstoken|refreshtoken|idtoken|secret|jwt|cookie|credential|apikey)$/i;

const REDACTED = "[REDACTED]";

function redactString(value: string): string {
  return value
    .replace(/Bearer\s+[A-Za-z0-9._~+/=-]+/gi, `Bearer ${REDACTED}`)
    .replace(/\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b/g, REDACTED);
}

export function redactValue(input: unknown, depth = 0): unknown {
  if (depth > 8) {
    return "[MAX_DEPTH]";
  }
  if (input === null || input === undefined) {
    return input;
  }
  if (typeof input === "string") {
    return redactString(input);
  }
  if (typeof input !== "object") {
    return input;
  }
  if (Array.isArray(input)) {
    return input.map((item) => redactValue(item, depth + 1));
  }
  const out: Record<string, unknown> = {};
  for (const [key, val] of Object.entries(input as Record<string, unknown>)) {
    if (SENSITIVE_KEY_PATTERN.test(key.replace(/[_-]/g, ""))) {
      out[key] = REDACTED;
    } else {
      out[key] = redactValue(val, depth + 1);
    }
  }
  return out;
}

export type LogSink = (line: string) => void;

export interface StructuredLogger {
  info(event: string, fields?: Record<string, unknown>): void;
  warn(event: string, fields?: Record<string, unknown>): void;
  error(event: string, fields?: Record<string, unknown>): void;
}

export function createStructuredLogger(
  sink: LogSink = (line) => process.stdout.write(`${line}\n`)
): StructuredLogger {
  const emit = (
    level: "info" | "warn" | "error",
    event: string,
    fields: Record<string, unknown> = {}
  ) => {
    const safeFields = redactValue(fields) as Record<string, unknown>;
    const payload = {
      ts: new Date().toISOString(),
      level,
      event,
      ...safeFields,
    };
    sink(JSON.stringify(payload));
  };

  return {
    info: (event, fields) => emit("info", event, fields),
    warn: (event, fields) => emit("warn", event, fields),
    error: (event, fields) => emit("error", event, fields),
  };
}

export const CONTRACT_VERSION = "v1" as const;

export type ApiErrorCode =
  | "VALIDATION_ERROR"
  | "UNAUTHORIZED"
  | "FORBIDDEN"
  | "NOT_FOUND"
  | "CONFLICT"
  | "RATE_LIMITED"
  | "UNAVAILABLE"
  | "INTERNAL_ERROR";

export interface ApiErrorBody {
  code: ApiErrorCode;
  message: string;
  retryable: boolean;
  requestId?: string;
}

export interface ApiMeta {
  timestampEpochMs: number;
  nextCursor?: string | null;
  stale?: boolean;
}

export interface ApiEnvelope<T = unknown> {
  ok: boolean;
  contractVersion: typeof CONTRACT_VERSION;
  data?: T;
  error?: ApiErrorBody | null;
  meta: ApiMeta;
}

export function okEnvelope<T>(
  data: T,
  meta: Partial<ApiMeta> = {}
): ApiEnvelope<T> {
  const builtMeta: ApiMeta = {
    timestampEpochMs: meta.timestampEpochMs ?? Date.now(),
  };
  if (meta.nextCursor !== undefined) {
    builtMeta.nextCursor = meta.nextCursor;
  }
  if (meta.stale !== undefined) {
    builtMeta.stale = meta.stale;
  }
  return {
    ok: true,
    contractVersion: CONTRACT_VERSION,
    data,
    error: null,
    meta: builtMeta,
  };
}

export function errorEnvelope(
  code: ApiErrorCode,
  message: string,
  retryable: boolean,
  requestId?: string,
  meta: Partial<ApiMeta> = {}
): ApiEnvelope<null> {
  const errBody: ApiErrorBody = {
    code,
    message,
    retryable,
  };
  if (requestId) {
    errBody.requestId = requestId;
  }
  return {
    ok: false,
    contractVersion: CONTRACT_VERSION,
    data: null,
    error: errBody,
    meta: {
      timestampEpochMs: meta.timestampEpochMs ?? Date.now(),
    },
  };
}

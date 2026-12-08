import type { NextFunction, Request, Response } from "express";
import { ZodError } from "zod";
import { ApiErrorCode, errorEnvelope } from "./envelope";
import { requestRouteForLog, type StructuredLogger } from "./logger";

export class AppError extends Error {
  public readonly statusCode: number;
  public readonly code: ApiErrorCode;
  public readonly retryable: boolean;
  public readonly retryAfterSec?: number;

  constructor(
    statusCode: number,
    code: ApiErrorCode,
    message: string,
    options: { retryable?: boolean; retryAfterSec?: number } = {}
  ) {
    super(message);
    this.name = "AppError";
    this.statusCode = statusCode;
    this.code = code;
    this.retryable = options.retryable ?? (statusCode === 429 || statusCode >= 500);
    this.retryAfterSec = options.retryAfterSec;
  }
}

export function notFoundHandler(req: Request, res: Response): void {
  const requestId = (req as RequestWithId).requestId;
  res
    .status(404)
    .json(errorEnvelope("NOT_FOUND", "Endpoint tidak ditemukan", false, requestId));
}

export interface RequestWithId extends Request {
  requestId?: string;
}

export function createErrorHandler(logger: StructuredLogger) {
  return (err: unknown, req: Request, res: Response, _next: NextFunction): void => {
    const requestId = (req as RequestWithId).requestId;

    if (err instanceof AppError) {
      if (err.retryAfterSec !== undefined) {
        res.setHeader("Retry-After", String(err.retryAfterSec));
      }
      res
        .status(err.statusCode)
        .json(errorEnvelope(err.code, err.message, err.retryable, requestId));
      return;
    }

    if (err instanceof ZodError) {
      const firstIssue = err.issues[0];
      const msg = firstIssue
        ? `Input tidak valid (${firstIssue.path.join(".") || "body"}): ${firstIssue.message}`
        : "Input tidak valid";
      res
        .status(400)
        .json(errorEnvelope("VALIDATION_ERROR", msg, false, requestId));
      return;
    }

    const syntaxErr = err as { type?: string; status?: number; message?: string };
    if (syntaxErr?.type === "entity.too.large") {
      res
        .status(413)
        .json(
          errorEnvelope(
            "VALIDATION_ERROR",
            "Ukuran payload melebihi batas maksimum 64kb",
            false,
            requestId
          )
        );
      return;
    }
    if (syntaxErr?.type === "entity.parse.failed") {
      res
        .status(400)
        .json(errorEnvelope("VALIDATION_ERROR", "Format JSON tidak valid", false, requestId));
      return;
    }
    if (syntaxErr?.message === "CORS_ORIGIN_DENIED") {
      res
        .status(403)
        .json(errorEnvelope("FORBIDDEN", "Origin permintaan tidak diizinkan", false, requestId));
      return;
    }

    logger.error("unhandled_error", {
      requestId,
      method: req.method,
      path: requestRouteForLog(req),
      errorName: err instanceof Error ? err.name : "UnknownError",
    });

    res
      .status(500)
      .json(
        errorEnvelope(
          "INTERNAL_ERROR",
          "Terjadi gangguan internal server. Silakan coba lagi nanti.",
          true,
          requestId
        )
      );
  };
}

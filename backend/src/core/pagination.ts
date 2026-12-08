import { AppError } from "./errors";

export const DEFAULT_PAGE_LIMIT = 20;
export const MAX_PAGE_LIMIT = 50;

export interface CursorPageParams {
  cursor: string | null;
  offset: number;
  limit: number;
}

export interface CursorPageResult<T> {
  items: T[];
  nextCursor: string | null;
}

export function encodeOffsetCursor(offset: number): string {
  return Buffer.from(JSON.stringify({ o: offset }), "utf8").toString("base64url");
}

export function decodeOffsetCursor(cursor: string): number {
  try {
    const decoded = JSON.parse(
      Buffer.from(cursor, "base64url").toString("utf8")
    ) as { o?: unknown };
    if (typeof decoded.o !== "number" || !Number.isInteger(decoded.o) || decoded.o < 0) {
      throw new Error("Invalid cursor offset");
    }
    return decoded.o;
  } catch {
    throw new AppError(400, "VALIDATION_ERROR", "Cursor paginasi tidak valid");
  }
}

export function parseCursorPagination(query: {
  cursor?: unknown;
  limit?: unknown;
}): CursorPageParams {
  let limit = DEFAULT_PAGE_LIMIT;
  if (query.limit !== undefined && query.limit !== "") {
    const raw = String(query.limit).trim();
    if (!/^\d+$/.test(raw)) {
      throw new AppError(400, "VALIDATION_ERROR", "Parameter limit harus berupa bilangan bulat");
    }
    limit = Number.parseInt(raw, 10);
    if (limit < 1 || limit > MAX_PAGE_LIMIT) {
      throw new AppError(
        400,
        "VALIDATION_ERROR",
        `Parameter limit harus antara 1 dan ${MAX_PAGE_LIMIT}`
      );
    }
  }

  let cursor: string | null = null;
  let offset = 0;
  if (query.cursor !== undefined && query.cursor !== "") {
    if (typeof query.cursor !== "string") {
      throw new AppError(400, "VALIDATION_ERROR", "Parameter cursor tidak valid");
    }
    cursor = query.cursor.trim();
    offset = decodeOffsetCursor(cursor);
  }

  return { cursor, offset, limit };
}

export function paginateArray<T>(
  allItems: readonly T[],
  params: CursorPageParams
): CursorPageResult<T> {
  const slice = allItems.slice(params.offset, params.offset + params.limit);
  const nextOffset = params.offset + slice.length;
  const hasMore = nextOffset < allItems.length;
  return {
    items: slice,
    nextCursor: hasMore ? encodeOffsetCursor(nextOffset) : null,
  };
}

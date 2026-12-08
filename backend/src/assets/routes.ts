import fs from "node:fs";
import path from "node:path";
import { Router, type NextFunction, type Request, type Response } from "express";
import { z } from "zod";
import type { AppConfig } from "../config/env";
import { errorEnvelope, okEnvelope } from "../core/envelope";
import { AppError } from "../core/errors";
import type { JulangModuleRegistrar } from "../core/extensionPoints";
import { createRateLimitMiddleware } from "../core/rateLimit";

const PACK_ID_RE = /^[a-z0-9][a-z0-9_-]{2,63}$/;
const PLACE_ID_RE = /^[a-z0-9][a-z0-9_-]{0,63}$/;
const FILE_NAME_RE = /^[a-z0-9][a-z0-9._-]{1,79}\.zip$/;
const SHA256_RE = /^[a-f0-9]{64}$/;

const PackEntrySchema = z
  .object({
    packId: z.string().regex(PACK_ID_RE),
    assetId: z.string().min(1).max(80),
    placeId: z.string().regex(PLACE_ID_RE),
    title: z.string().min(1).max(160),
    summary: z.string().min(1).max(400),
    version: z.string().min(1).max(32),
    minAppVersionCode: z.number().int().min(1),
    sha256: z.string().regex(SHA256_RE),
    byteSize: z.number().int().positive(),
    license: z.string().min(1).max(160),
    attribution: z.string().min(1).max(200),
    updatedAtIso: z.string().min(1).max(64),
    classification: z.literal("ILLUSTRATIVE_3D_RECONSTRUCTION"),
    downloadPath: z.string().min(1).max(200),
    fileName: z.string().regex(FILE_NAME_RE),
  })
  .strict();

const PackCatalogSchema = z
  .object({
    schemaVersion: z.number().int().min(1),
    packs: z.array(PackEntrySchema),
  })
  .strict();

export type AssetPackEntry = z.infer<typeof PackEntrySchema>;
export type AssetPackCatalog = z.infer<typeof PackCatalogSchema>;

export interface AssetRoutesDeps {
  config: AppConfig;
  packsDir?: string;
}

export function resolveDefaultPacksDir(): string {
  const candidates = [
    path.resolve(process.cwd(), "../assets/downloads/packs"),
    path.resolve(process.cwd(), "assets/downloads/packs"),
    path.resolve(__dirname, "../../../assets/downloads/packs"),
  ];
  for (const candidate of candidates) {
    if (fs.existsSync(path.join(candidate, "catalog_v1.json"))) {
      return candidate;
    }
  }
  return candidates[0];
}

export function loadPackCatalog(packsDir: string): AssetPackCatalog {
  const root = fs.realpathSync(packsDir);
  const catalogPath = path.resolve(root, "catalog_v1.json");
  if (!catalogPath.startsWith(root + path.sep)) {
    throw new AppError(500, "INTERNAL_ERROR", "Lokasi katalog paket aset tidak valid");
  }
  const raw = JSON.parse(fs.readFileSync(catalogPath, "utf8")) as unknown;
  return PackCatalogSchema.parse(raw);
}

function parseByteRange(
  rangeHeader: string,
  totalBytes: number
): { start: number; end: number } | null {
  const match = /^bytes=(\d+)-(\d*)$/.exec(rangeHeader.trim());
  if (!match) {
    return null;
  }
  const start = Number(match[1]);
  const end = match[2] === "" ? totalBytes - 1 : Math.min(Number(match[2]), totalBytes - 1);
  if (!Number.isSafeInteger(start) || !Number.isSafeInteger(end) || start < 0 || start > end || start >= totalBytes) {
    return null;
  }
  return { start, end };
}

function resolvePackBinary(packsRoot: string, fileName: string): { filePath: string; size: number } {
  if (!FILE_NAME_RE.test(fileName)) {
    throw new AppError(500, "INTERNAL_ERROR", "Nama berkas paket aset tidak valid");
  }
  const candidate = path.resolve(packsRoot, fileName);
  if (!candidate.startsWith(packsRoot + path.sep) || !fs.existsSync(candidate)) {
    throw new AppError(404, "NOT_FOUND", "Berkas paket aset tidak ditemukan");
  }
  const realFile = fs.realpathSync(candidate);
  if (!realFile.startsWith(packsRoot + path.sep)) {
    throw new AppError(403, "FORBIDDEN", "Akses berkas paket aset ditolak");
  }
  const stat = fs.statSync(realFile);
  if (!stat.isFile() || stat.size <= 0) {
    throw new AppError(404, "NOT_FOUND", "Berkas paket aset tidak tersedia");
  }
  return { filePath: realFile, size: stat.size };
}

export function assetsRegistrar(deps: AssetRoutesDeps): JulangModuleRegistrar {
  return {
    mountPrefix: "/api/v1/assets",
    register(registry) {
      registry.mount("/api/v1/assets", createAssetsRouter(deps));
    },
  };
}

export function createAssetsRouter(deps: AssetRoutesDeps): Router {
  const packsRoot = fs.realpathSync(deps.packsDir ?? resolveDefaultPacksDir());
  const catalog = loadPackCatalog(packsRoot);
  const packMap = new Map<string, AssetPackEntry>(catalog.packs.map((pack) => [pack.packId, pack]));

  const router = Router();
  router.use(
    createRateLimitMiddleware({
      windowMs: deps.config.rateLimitWindowMs,
      maxRequests: deps.config.rateLimitMaxIp,
      keyExtractor: (req) => "assets-ip:" + req.ip,
    })
  );

  const wrap =
    (fn: (req: Request, res: Response) => unknown) =>
    (req: Request, res: Response, next: NextFunction): void => {
      Promise.resolve()
        .then(() => fn(req, res))
        .catch(next);
    };

  router.get(
    "/packs",
    wrap((req, res) => {
      const placeId = req.query.placeId;
      let filtered = catalog.packs;
      if (placeId !== undefined) {
        if (typeof placeId !== "string" || !PLACE_ID_RE.test(placeId)) {
          throw new AppError(400, "VALIDATION_ERROR", "Parameter placeId tidak valid");
        }
        filtered = catalog.packs.filter((pack) => pack.placeId === placeId);
      }
      res.setHeader("Cache-Control", "public, max-age=300");
      res.json(
        okEnvelope(
          {
            schemaVersion: catalog.schemaVersion,
            packs: filtered,
          },
          { stale: false }
        )
      );
    })
  );

  router.get(
    "/packs/:packId/download",
    wrap((req, res) => {
      const packId = String(req.params.packId ?? "");
      if (!PACK_ID_RE.test(packId)) {
        throw new AppError(400, "VALIDATION_ERROR", "ID paket aset tidak valid");
      }
      const entry = packMap.get(packId);
      if (!entry) {
        throw new AppError(404, "NOT_FOUND", "Paket aset tidak ditemukan");
      }

      const { filePath, size } = resolvePackBinary(packsRoot, entry.fileName);
      res.setHeader("Accept-Ranges", "bytes");
      res.setHeader("Content-Type", "application/zip");
      res.setHeader("Content-Disposition", `attachment; filename="${entry.fileName}"`);
      res.setHeader("ETag", `"${entry.sha256}"`);
      res.setHeader("X-Content-Sha256", entry.sha256);
      res.setHeader("Cache-Control", "public, max-age=86400");

      const rangeHeader = req.header("Range");
      if (rangeHeader) {
        const parsed = parseByteRange(rangeHeader, size);
        if (!parsed) {
          res.setHeader("Content-Range", `bytes */${size}`);
          res
            .status(416)
            .json(errorEnvelope("VALIDATION_ERROR", "Rentang byte tidak valid untuk paket ini", false));
          return;
        }
        const length = parsed.end - parsed.start + 1;
        res.status(206);
        res.setHeader("Content-Range", `bytes ${parsed.start}-${parsed.end}/${size}`);
        res.setHeader("Content-Length", String(length));
        fs.createReadStream(filePath, { start: parsed.start, end: parsed.end }).pipe(res);
        return;
      }

      res.status(200);
      res.setHeader("Content-Length", String(size));
      fs.createReadStream(filePath).pipe(res);
    })
  );

  return router;
}

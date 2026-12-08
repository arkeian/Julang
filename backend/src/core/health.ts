import { Router } from "express";
import { okEnvelope } from "./envelope";

export function createHealthRouter(options: {
  isReady?: () => boolean;
  mountedModules?: () => readonly string[];
} = {}): Router {
  const router = Router();
  const startedAtEpochMs = Date.now();

  router.get("/healthz", (_req, res) => {
    res.json(
      okEnvelope({
        status: "ok",
        uptimeMs: Date.now() - startedAtEpochMs,
      })
    );
  });

  router.get("/readyz", (_req, res) => {
    const ready = options.isReady ? options.isReady() : true;
    const modules = options.mountedModules ? options.mountedModules() : [];
    res.status(ready ? 200 : 503).json(
      okEnvelope({
        ready,
        modules,
      })
    );
  });

  return router;
}

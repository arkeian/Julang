import "dotenv/config";
import fs from "node:fs";
import path from "node:path";
import { createAiRouter } from "./ai/routes";
import { createApp } from "./app";
import { createAssetsRouter, resolveDefaultPacksDir } from "./assets/routes";
import { SqliteAuthStore } from "./auth/sqliteStore";
import { createCommunityRetrieval } from "./community/retrieval";
import { createCommunityRouter } from "./community/routes";
import { seedCommunityCorpusIfEmpty } from "./community/seed";
import { CommunityStore } from "./community/store";
import { ConfigValidationError, loadAuthDatabasePath, loadConfig } from "./config/env";
import { createStructuredLogger } from "./core/logger";
import { createPlacesRouter } from "./places/routes";
import { loadLegacyCatalog, PlacesService } from "./places/service";

const logger = createStructuredLogger();

function resolveCatalogPath(): string {
  const candidates = [
    path.resolve(process.cwd(), "../app/src/main/assets/culture_places.json"),
    path.resolve(process.cwd(), "app/src/main/assets/culture_places.json"),
    path.resolve(__dirname, "../../../app/src/main/assets/culture_places.json"),
  ];
  return candidates.find((c) => fs.existsSync(c)) ?? candidates[0];
}

async function main(): Promise<void> {
  let config;
  let authStore: SqliteAuthStore;
  let communityStore: CommunityStore;
  let placesService: PlacesService;

  try {
    config = loadConfig(process.env);
    const authDbPath = loadAuthDatabasePath(process.env);
    const dataDir = path.dirname(authDbPath);
    fs.mkdirSync(dataDir, { recursive: true, mode: 0o700 });
    authStore = new SqliteAuthStore(authDbPath);
    placesService = new PlacesService(loadLegacyCatalog(resolveCatalogPath()), path.join(dataDir, "places-state.json"));
    communityStore = new CommunityStore(path.join(dataDir, "community.sqlite"), {
      placeAllowed(placeId) { try { placesService.place(placeId); return true; } catch { return false; } },
      mediaAllowed(mediaId) { return communityStore.hasMedia(mediaId); },
    }, undefined, {
      maxOwnerBytes: config.communityMediaMaxOwnerBytes,
      maxTotalBytes: config.communityMediaMaxTotalBytes,
    });
    const seedResult = await seedCommunityCorpusIfEmpty(authStore, communityStore);
    if (seedResult.seeded) {
      logger.info("community_corpus_seeded", { users: seedResult.users, threads: seedResult.threads, comments: seedResult.comments });
    }
  } catch (err) {
    if (err instanceof ConfigValidationError) {
      logger.error("startup_config_invalid", { reason: err.message });
    } else {
      logger.error("startup_storage_failed", { reason: "durable_storage_unavailable" });
    }
    process.exit(1);
    return;
  }

  const retrieval = createCommunityRetrieval(communityStore, authStore);
  const { app } = createApp({
    config,
    logger,
    authStore,
    routers: {
      "/api/v1/places": createPlacesRouter({ config, authStore, service: placesService }),
      "/api/v1/community": createCommunityRouter({ config, authStore, store: communityStore }),
      "/api/v1/ai": createAiRouter({ config, authStore, retrieval, placesService }),
      "/api/v1/assets": createAssetsRouter({ config, packsDir: resolveDefaultPacksDir() }),
    },
    onAccountDeleted(userId) {
      placesService.purgeAccount(userId);
      communityStore.eraseAccount(userId);
    },
  });

  const server = app.listen(config.port, "127.0.0.1", () => {
    logger.info("server_started", {
      port: config.port,
      nodeEnv: config.nodeEnv,
      googleConfigured: config.googleClientId !== null,
      modules: ["places", "community", "ai", "assets"],
    });
  });
  server.requestTimeout = 15000;
  server.headersTimeout = 10000;

  const shutdown = (signal: string) => {
    logger.info("server_shutting_down", { signal });
    server.close(() => {
      try { communityStore.close(); } catch { /* Already closed */ }
      authStore.close();
      process.exit(0);
    });
  };
  process.on("SIGTERM", () => shutdown("SIGTERM"));
  process.on("SIGINT", () => shutdown("SIGINT"));
}

void main();

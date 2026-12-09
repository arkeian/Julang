import "dotenv/config";
import fs from "node:fs";
import path from "node:path";
import { createApp } from "./app";
import { assetsRegistrar, resolveDefaultPacksDir } from "./assets/routes";
import { aiRegistrar } from "./ai/routes";
import { SqliteAuthStore } from "./auth/sqliteStore";
import { createCommunityRetrieval } from "./community/retrieval";
import { createCommunityModule } from "./community/routes";
import { CommunityStore } from "./community/store";
import { ConfigValidationError, loadAuthDatabasePath, loadConfig } from "./config/env";
import { createStructuredLogger } from "./core/logger";
import { placesRegistrar } from "./places/routes";
import { loadLegacyCatalog, PlacesService } from "./places/service";

const logger = createStructuredLogger();

function resolveCatalogPath(): string {
  const candidates = [
    path.resolve(process.cwd(), "../app/src/main/assets/culture_places.json"),
    path.resolve(process.cwd(), "app/src/main/assets/culture_places.json"),
    path.resolve(__dirname, "../../../app/src/main/assets/culture_places.json"),
  ];
  for (const candidate of candidates) {
    if (fs.existsSync(candidate)) {
      return candidate;
    }
  }
  return candidates[0];
}

function main(): void {
  let config;
  let authStore: SqliteAuthStore;
  let communityStore: CommunityStore;
  let placesService: PlacesService;

  try {
    config = loadConfig(process.env);
    const authDbPath = loadAuthDatabasePath(process.env);
    fs.mkdirSync(path.dirname(authDbPath), { recursive: true });
    authStore = new SqliteAuthStore(authDbPath);

    const dataDir = path.dirname(authDbPath);
    placesService = new PlacesService(
      loadLegacyCatalog(resolveCatalogPath()),
      path.join(dataDir, "places-state.json")
    );
    communityStore = new CommunityStore(path.join(dataDir, "community.sqlite"), {
      placeAllowed(placeId) {
        try {
          placesService.place(placeId);
          return true;
        } catch {
          return false;
        }
      },
      mediaAllowed(mediaId) {
        return communityStore.hasMedia(mediaId);
      },
    });
  } catch (err) {
    if (err instanceof ConfigValidationError) {
      logger.error("startup_config_invalid", { reason: err.message });
      process.exit(1);
      return;
    }
    logger.error("startup_storage_failed", { reason: "durable_storage_unavailable" });
    process.exit(1);
    return;
  }

  const retrieval = createCommunityRetrieval(communityStore, authStore);
  const { app } = createApp({
    config,
    logger,
    authStore,
    registrars: [
      placesRegistrar({ config, authStore, service: placesService }),
      createCommunityModule({ config, authStore, store: communityStore }),
      aiRegistrar({ config, authStore, retrieval, placesService }),
      assetsRegistrar({ config, packsDir: resolveDefaultPacksDir() }),
    ],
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
      try {
        communityStore.close();
      } catch {
        // Already closed
      }
      authStore.close();
      process.exit(0);
    });
  };

  process.on("SIGTERM", () => shutdown("SIGTERM"));
  process.on("SIGINT", () => shutdown("SIGINT"));
}

main();

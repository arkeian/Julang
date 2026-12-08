import "dotenv/config";
import { createApp } from "./app";
import { ConfigValidationError, loadConfig, loadAuthDatabasePath } from "./config/env";
import { SqliteAuthStore } from './auth/sqliteStore';
import { createStructuredLogger } from "./core/logger";

const logger = createStructuredLogger();

function main(): void {
  let config;
  let authStore: SqliteAuthStore;
  try {
    config = loadConfig(process.env);
    authStore = new SqliteAuthStore(loadAuthDatabasePath(process.env));
  } catch (err) {
    if (err instanceof ConfigValidationError) {
      logger.error("startup_config_invalid", { reason: err.message });
      process.exit(1);
      return;
    }
    logger.error('startup_storage_failed', {reason:'durable_auth_unavailable'});
    process.exit(1);
    return;
  }

  const { app } = createApp({ config, logger, authStore });
  const server = app.listen(config.port, '127.0.0.1', () => {
    logger.info("server_started", {
      port: config.port,
      nodeEnv: config.nodeEnv,
      googleConfigured: config.googleClientId !== null,
    });
  });

  server.requestTimeout = 15000;
  server.headersTimeout = 10000;

  const shutdown = (signal: string) => {
    logger.info("server_shutting_down", { signal });
    server.close(() => {
      authStore.close();
      process.exit(0);
    });
  };

  process.on("SIGTERM", () => shutdown("SIGTERM"));
  process.on("SIGINT", () => shutdown("SIGINT"));
}

main();

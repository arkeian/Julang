import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { ConfigValidationError, loadConfig, loadAuthDatabasePath } from "../../src/config/env";

const VALID_ENV = {
  PORT: "0",
  NODE_ENV: "test",
  JWT_SECRET: "x9K!mP2qR7vW4zB8nL5tY1cF6hJ3dG0sA",
  JWT_ISSUER: "https://api.julang.test",
  JWT_AUDIENCE: "julang-android-test",
  CORS_ALLOWED_ORIGINS: "https://julang.example,http://localhost:3000",
};

describe("loadConfig fail-closed validation", () => {
  it('requires an explicit absolute durable path in production',()=>{
    assert.throws(()=>loadAuthDatabasePath({NODE_ENV:'production'}),ConfigValidationError);
    assert.throws(()=>loadAuthDatabasePath({AUTH_DATABASE_PATH:'relative.sqlite'}),ConfigValidationError);
    assert.equal(loadAuthDatabasePath({NODE_ENV:'production',AUTH_DATABASE_PATH:'/tmp/synthetic-auth.sqlite'}),'/tmp/synthetic-auth.sqlite');
  });
  it('applies the production path requirement after environment normalization',()=>{
    assert.equal(loadConfig({...VALID_ENV,NODE_ENV:' production '}).nodeEnv,'production');
    assert.throws(()=>loadAuthDatabasePath({NODE_ENV:' production '}),ConfigValidationError);
  });
  it("accepts valid 32+ byte secret and explicit CORS allowlist", () => {
    const cfg = loadConfig(VALID_ENV);
    assert.equal(cfg.jwtIssuer, "https://api.julang.test");
    assert.equal(cfg.jwtAudience, "julang-android-test");
    assert.deepEqual(cfg.corsAllowedOrigins, [
      "https://julang.example",
      "http://localhost:3000",
    ]);
    assert.equal(cfg.googleClientId, null);
  });

  it("rejects missing or empty JWT_SECRET", () => {
    assert.throws(
      () => loadConfig({ ...VALID_ENV, JWT_SECRET: undefined }),
      ConfigValidationError
    );
    assert.throws(
      () => loadConfig({ ...VALID_ENV, JWT_SECRET: "   " }),
      ConfigValidationError
    );
  });

  it("rejects short JWT_SECRET below 32 UTF-8 bytes", () => {
    assert.throws(
      () => loadConfig({ ...VALID_ENV, JWT_SECRET: "short-secret-under-32-bytes" }),
      ConfigValidationError
    );
  });

  it("rejects placeholder or low-entropy JWT_SECRET", () => {
    assert.throws(
      () =>
        loadConfig({
          ...VALID_ENV,
          JWT_SECRET: "REPLACE_WITH_AT_LEAST_32_RANDOM_BYTES",
        }),
      ConfigValidationError
    );
    assert.throws(
      () =>
        loadConfig({
          ...VALID_ENV,
          JWT_SECRET: "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        }),
      ConfigValidationError
    );
  });

  it("rejects wildcard '*' CORS_ALLOWED_ORIGINS", () => {
    assert.throws(
      () => loadConfig({ ...VALID_ENV, CORS_ALLOWED_ORIGINS: "*" }),
      ConfigValidationError
    );
  });

  it("rejects missing JWT_ISSUER or JWT_AUDIENCE", () => {
    assert.throws(
      () => loadConfig({ ...VALID_ENV, JWT_ISSUER: "" }),
      ConfigValidationError
    );
    assert.throws(
      () => loadConfig({ ...VALID_ENV, JWT_AUDIENCE: undefined }),
      ConfigValidationError
    );
  });
});

import { SqliteAuthStore } from "../../src/auth/sqliteStore";
import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import fs from "node:fs";
import { IncomingMessage, ServerResponse } from "node:http";
import type { Socket } from "node:net";
import path from "node:path";
import { Duplex } from "node:stream";
import { test } from "node:test";
import type { Express } from "express";
import { createApp } from "../../src/app";
import { createAssetsRouter } from "../../src/assets/routes";
import { loadConfig } from "../../src/config/env";
import { createStructuredLogger } from "../../src/core/logger";

async function dispatch(
  app: Express,
  method: string,
  urlPath: string,
  headers: Record<string, string> = {}
) {
  const chunks: Buffer[] = [];
  const socket = new Duplex({
    read() {},
    write(chunk, _encoding, done) {
      chunks.push(Buffer.from(chunk));
      done();
    },
  }) as Socket;
  Object.defineProperty(socket, "remoteAddress", { value: "127.0.0.1" });

  const req = new IncomingMessage(socket);
  req.method = method;
  req.url = urlPath;
  const normalizedHeaders = Object.fromEntries(
    Object.entries(headers).map(([key, value]) => [key.toLowerCase(), value])
  );
  req.headers = { host: "localhost", connection: "close", ...normalizedHeaders };
  req.httpVersion = "1.1";
  req.httpVersionMajor = 1;
  req.httpVersionMinor = 1;
  req.complete = true;

  const res = new ServerResponse(req);
  res.assignSocket(socket);
  const finished = new Promise<void>((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`Timeout dispatching ${method} ${urlPath}`)), 3000);
    res.on("finish", () => {
      clearTimeout(timer);
      resolve();
    });
    res.on("error", (err) => {
      clearTimeout(timer);
      reject(err);
    });
  });

  req.push(null);
  app(req, res);
  await finished;

  const raw = Buffer.concat(chunks);
  const sep = raw.indexOf("\r\n\r\n");
  const body = sep >= 0 ? raw.subarray(sep + 4) : raw;
  socket.destroy();

  const contentType = String(res.getHeader("content-type") ?? "");
  return {
    status: res.statusCode,
    headers: res.getHeaders(),
    bytes: body,
    json: contentType.includes("json") ? JSON.parse(body.toString("utf8")) : null,
  };
}

function buildTestApp() {
  const config = loadConfig({
    NODE_ENV: "test",
    PORT: "0",
    JWT_SECRET: randomBytes(48).toString("base64"),
    JWT_ISSUER: "https://julang.test",
    JWT_AUDIENCE: "w08-test",
    CORS_ALLOWED_ORIGINS: "https://julang.test",
    RATE_LIMIT_MAX_IP: "1000",
    RATE_LIMIT_MAX_ACCOUNT: "1000",
  });
  const packsDir = path.resolve(process.cwd(), "../assets/downloads/packs");
  const authStore = new SqliteAuthStore(":memory:");
  const { app } = createApp({
    config,
    authStore,
    routers: { "/api/v1/assets": createAssetsRouter({ config, packsDir }) },
    logger: createStructuredLogger(() => {}),
  });
  return { app, packsDir };
}

test("W08 assets API serves pack catalog, full SHA-256 download, byte ranges, and rejects bad paths", async () => {
  const { app, packsDir } = buildTestApp();

  const catalogRes = await dispatch(app, "GET", "/api/v1/assets/packs?placeId=borobudur");
  assert.equal(catalogRes.status, 200);
  assert.equal(catalogRes.json.ok, true);
  assert.equal(catalogRes.json.data.packs.length, 1);

  const pack = catalogRes.json.data.packs[0];
  assert.equal(pack.packId, "borobudur_3d_pack");
  assert.equal(pack.classification, "ILLUSTRATIVE_3D_RECONSTRUCTION");

  const emptyFilterRes = await dispatch(app, "GET", "/api/v1/assets/packs?placeId=prambanan");
  assert.equal(emptyFilterRes.status, 200);
  assert.equal(emptyFilterRes.json.data.packs.length, 0);

  const fullRes = await dispatch(app, "GET", "/api/v1/assets/packs/borobudur_3d_pack/download");
  assert.equal(fullRes.status, 200);
  assert.equal(fullRes.headers["accept-ranges"], "bytes");
  assert.equal(fullRes.headers["x-content-sha256"], pack.sha256);

  const expectedZip = fs.readFileSync(path.join(packsDir, "borobudur_v1.pack.zip"));
  const digest = createHash("sha256").update(fullRes.bytes).digest("hex");
  assert.equal(fullRes.bytes.length, expectedZip.length);
  assert.equal(digest, pack.sha256);

  const part1 = await dispatch(app, "GET", "/api/v1/assets/packs/borobudur_3d_pack/download", {
    Range: "bytes=0-1023",
  });
  assert.equal(part1.status, 206);
  assert.equal(part1.headers["content-range"], `bytes 0-1023/${expectedZip.length}`);
  assert.equal(part1.bytes.length, 1024);

  const part2 = await dispatch(app, "GET", "/api/v1/assets/packs/borobudur_3d_pack/download", {
    Range: `bytes=1024-${expectedZip.length - 1}`,
  });
  assert.equal(part2.status, 206);
  assert.equal(Buffer.concat([part1.bytes, part2.bytes]).equals(expectedZip), true);

  const badRange = await dispatch(app, "GET", "/api/v1/assets/packs/borobudur_3d_pack/download", {
    Range: `bytes=${expectedZip.length + 10}-${expectedZip.length + 50}`,
  });
  assert.equal(badRange.status, 416);

  const badPackId = await dispatch(app, "GET", "/api/v1/assets/packs/..%2F..%2Fetc/download");
  assert.equal(badPackId.status, 400);

  const missingPack = await dispatch(app, "GET", "/api/v1/assets/packs/unknown_pack/download");
  assert.equal(missingPack.status, 404);
});

import { SqliteAuthStore } from "../../src/auth/sqliteStore";
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
import { IncomingMessage, ServerResponse } from "node:http";
import type { Socket } from "node:net";
import { Duplex } from "node:stream";
import { test } from "node:test";
import type { Express } from "express";
import { createAiRouter } from "../../src/ai/routes";
import { createApp } from "../../src/app";
import { signAccessToken } from "../../src/auth/jwt";
import { createCommunityRetrieval } from "../../src/community/retrieval";
import { createCommunityRouter } from "../../src/community/routes";
import { seedCommunityCorpusIfEmpty } from "../../src/community/seed";
import { CommunityStore } from "../../src/community/store";
import { loadConfig } from "../../src/config/env";
import { createStructuredLogger } from "../../src/core/logger";
import { loadLegacyCatalog, PlacesService } from "../../src/places/service";

async function dispatch(app: Express, method: string, urlPath: string, body?: unknown, token?: string) {
  const bytes = body === undefined ? Buffer.alloc(0) : Buffer.from(JSON.stringify(body));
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
  req.headers = {
    host: "localhost",
    connection: "close",
    "content-type": "application/json",
    "content-length": String(bytes.length),
    ...(token ? { authorization: "Bearer " + token } : {}),
  };
  req.httpVersion = "1.1";
  req.httpVersionMajor = 1;
  req.httpVersionMinor = 1;
  req.complete = true;

  const res = new ServerResponse(req);
  res.assignSocket(socket);
  const finished = new Promise<void>((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error(`Timeout dispatching ${urlPath}`)), 3000);
    res.on("finish", () => {
      clearTimeout(timer);
      resolve();
    });
    res.on("error", (err) => {
      clearTimeout(timer);
      reject(err);
    });
  });

  req.push(bytes);
  req.push(null);
  app(req, res);
  await finished;

  const raw = Buffer.concat(chunks);
  const sep = raw.indexOf("\r\n\r\n");
  const payload = sep >= 0 ? raw.subarray(sep + 4) : raw;
  socket.destroy();
  return {
    status: res.statusCode,
    json: JSON.parse(payload.toString("utf8")),
  };
}

test("seeded 160-post multi-account corpus populates Community & enables AI thread+comment grounding", async () => {
  const config = loadConfig({
    NODE_ENV: "test",
    PORT: "0",
    JWT_SECRET: randomBytes(48).toString("base64"),
    JWT_ISSUER: "https://julang.test",
    JWT_AUDIENCE: "seed-test",
    CORS_ALLOWED_ORIGINS: "https://julang.test",
    RATE_LIMIT_MAX_IP: "1000",
    RATE_LIMIT_MAX_ACCOUNT: "1000",
  });
  const authStore = new SqliteAuthStore(":memory:");
  const placesService = new PlacesService(loadLegacyCatalog("../app/src/main/assets/culture_places.json"));
  const communityStore = new CommunityStore(":memory:", {
    placeAllowed(pid) {
      try {
        placesService.place(pid);
        return true;
      } catch {
        return false;
      }
    },
    mediaAllowed() {
      return false;
    },
  });

  try {
    const first = await seedCommunityCorpusIfEmpty(authStore, communityStore);
    assert.equal(first.seeded, true);
    assert.equal(first.users, 30);
    assert.equal(first.threads, 160);
    assert.ok(first.comments >= 300);

    // Idempotent second call must do nothing
    const second = await seedCommunityCorpusIfEmpty(authStore, communityStore);
    assert.equal(second.seeded, false);
    assert.equal(communityStore.counts().threads, 160);

    const viewer = await authStore.createUser({
      username: "viewer_seed_qa",
      email: "viewer_seed_qa@example.invalid",
      displayName: "Viewer QA",
      role: "MEMBER",
      badge: null,
      avatarUrl: null,
      bio: "",
      interests: [],
      language: "id",
      privacy: { profileVisibility: "PUBLIC", remoteAiConsent: false },
      authProvider: "PASSWORD",
      googleSub: null,
      passwordHash: "hash",
    });

    const retrieval = createCommunityRetrieval(communityStore, authStore);
    const { app } = createApp({
      config,
      authStore,
      logger: createStructuredLogger(() => {}),
      routers: { "/api/v1/community": createCommunityRouter({ config, authStore, store: communityStore }), "/api/v1/ai": createAiRouter({ config, authStore, retrieval, placesService }) },
    });

    const token = signAccessToken(config, {
      userId: viewer.userId,
      role: viewer.role,
      sessionId: "sess_seed_qa",
    });
    await authStore.registerFamilyJti("sess_seed_qa", token.jti);

    // Check public pagination across all 160 threads
    let collected = 0;
    let cursor: string | null = null;
    const authorsSeen = new Set<string>();
    do {
      const url = cursor ? `/api/v1/community/public/threads?order=NEWEST&cursor=${cursor}` : `/api/v1/community/public/threads?order=NEWEST`;
      const page = await dispatch(app, "GET", url);
      assert.equal(page.status, 200);
      for (const item of page.json.data.items) {
        authorsSeen.add(item.authorUserId);
      }
      collected += page.json.data.items.length;
      cursor = page.json.data.nextCursor;
    } while (cursor);
    assert.equal(collected, 160);
    assert.equal(authorsSeen.size, 30);

    // Check alternate sorts execute cleanly
    for (const order of ["BEST", "HOT", "CONTROVERSIAL", "OLDEST"]) {
      const res = await dispatch(app, "GET", `/api/v1/community/public/threads?order=${order}`);
      assert.equal(res.status, 200);
      assert.equal(res.json.data.items.length, 20);
    }

    // AI query must retrieve BOTH THREAD and COMMENT sources from distinct authors
    const aiRes = await dispatch(
      app,
      "POST",
      "/api/v1/ai/query",
      { query: "Punthuk Setumbu atau candi Borobudur lebih bagus?" },
      token.token
    );
    assert.equal(aiRes.status, 200);
    assert.equal(aiRes.json.data.grounded, true);
    const sources = aiRes.json.data.sources as Array<{ sourceType: string; canonicalLink: string }>;
    assert.equal(sources[0].sourceType, "PLACE_CATALOG");
    assert.equal(sources.some((s) => s.sourceType === "THREAD"), true);
    assert.equal(sources.some((s) => s.sourceType === "COMMENT"), true);
    assert.match(aiRes.json.data.summaryText, /Punthuk Setumbu|komunitas|pengunjung/i);
  } finally {
    communityStore.close();
  }
});

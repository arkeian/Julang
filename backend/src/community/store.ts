import { DatabaseSync, type SQLInputValue } from "node:sqlite";
import { randomBytes, createHash } from "node:crypto";
import { resolve } from "node:path";
import { z } from "zod";
import { DEFAULT_COMMUNITY_MEDIA_LIMITS, type CommunityMediaLimits } from "../config/env";
import { AppError } from "../core/errors";
import { ensurePrivateFile } from "../core/privateFile";
import { id, text, createSchema, replySchema, editSchema, querySchema, parse, missing, forbidden, conflict } from "./validation";

export interface Actor { userId: string; role: "MEMBER" | "MODERATOR" | "ADMIN"; }
export interface CommunityAdapters {
  placeAllowed: (placeId: string, actor: Actor) => boolean;
  mediaAllowed: (mediaId: string, actor: Actor, visibility: string) => boolean;
}
interface Row {
  seq: number; id: string; root: string | null; parent: string | null; owner: string;
  title: string; body: string; kind: "DISCUSSION" | "QUESTION" | "RECOMMENDATION" | "BROADCAST";
  community: string; visibility: "PUBLIC" | "AUTHENTICATED" | "PRIVATE";
  state: string; approval: string; revision: number; created: number; updated: number; places: string; media: string;
}
export interface SeedThreadInput {
  id: string; authorUserId: string; kind: "DISCUSSION" | "QUESTION" | "RECOMMENDATION" | "BROADCAST";
  community: string; visibility: "PUBLIC" | "AUTHENTICATED" | "PRIVATE"; placeIds: string[];
  title: string; body: string; createdAtEpochMs: number; updatedAtEpochMs: number;
  votes: Array<{ userId: string; value: -1 | 1 }>;
}
export interface SeedCommentInput {
  id: string; threadId: string; parentId: string | null; authorUserId: string; placeIds: string[];
  body: string; createdAtEpochMs: number; updatedAtEpochMs: number;
  votes: Array<{ userId: string; value: -1 | 1 }>;
}
export interface SeedBatchInput { threads: SeedThreadInput[]; comments: SeedCommentInput[]; }
export interface Content {
  id: string; threadId: string; parentId: string | null; authorUserId: string;
  title: string; body: string; kind: string; community: string; visibility: string;
  state: string; approval: string; revision: number; createdAtEpochMs: number; updatedAtEpochMs: number;
  placeIds: string[]; mediaIds: string[]; mediaUrls: string[];
  score: number; upvotes: number; downvotes: number; commentCount: number;
  myVote: number; saved: boolean; hidden: boolean;
}

const newId = (prefix: string) => prefix + randomBytes(12).toString("hex");
export const POLICY_VERSION = "community-v1";

export class CommunityStore {
  public readonly durable: boolean;
  private readonly db: DatabaseSync;
  private readonly mediaLimits: Readonly<CommunityMediaLimits>;

  constructor(
    file: string,
    private readonly adapters: CommunityAdapters = { placeAllowed: () => false, mediaAllowed: () => false },
    private readonly now: () => number = Date.now,
    mediaLimits: CommunityMediaLimits = DEFAULT_COMMUNITY_MEDIA_LIMITS
  ) {
    if (process.versions.node !== "22.22.2") {
      throw new Error("W06 requires tested Node 22.22.2; review node:sqlite before runtime upgrade");
    }
    if (
      !Number.isSafeInteger(mediaLimits.maxOwnerBytes) || !Number.isSafeInteger(mediaLimits.maxTotalBytes) ||
      mediaLimits.maxOwnerBytes < 1 || mediaLimits.maxTotalBytes < mediaLimits.maxOwnerBytes ||
      mediaLimits.maxOwnerBytes > 1024 * 1024 * 1024 || mediaLimits.maxTotalBytes > 16 * 1024 * 1024 * 1024
    ) {
      throw new Error("Invalid community media storage limits");
    }
    this.mediaLimits = Object.freeze({ ...mediaLimits });
    this.durable = file !== ":memory:";
    if (this.durable) ensurePrivateFile(resolve(file));
    this.db = new DatabaseSync(file, { timeout: 100, allowExtension: false });
    this.db.exec(`PRAGMA foreign_keys=ON; PRAGMA journal_mode=WAL; PRAGMA secure_delete=ON;
      CREATE TABLE IF NOT EXISTS community_meta(version INTEGER NOT NULL);
      INSERT INTO community_meta SELECT 1 WHERE NOT EXISTS(SELECT 1 FROM community_meta);
      CREATE TABLE IF NOT EXISTS content(seq INTEGER PRIMARY KEY AUTOINCREMENT,id TEXT UNIQUE NOT NULL,root TEXT REFERENCES content(id),
        parent TEXT REFERENCES content(id),owner TEXT NOT NULL,title TEXT NOT NULL,body TEXT NOT NULL,kind TEXT NOT NULL,
        community TEXT NOT NULL,visibility TEXT NOT NULL,state TEXT NOT NULL DEFAULT 'ACTIVE',approval TEXT NOT NULL,
        revision INTEGER NOT NULL DEFAULT 1,created INTEGER NOT NULL,updated INTEGER NOT NULL,places TEXT NOT NULL,media TEXT NOT NULL);
      CREATE INDEX IF NOT EXISTS content_root ON content(root,seq);
      CREATE INDEX IF NOT EXISTS content_feed ON content(state,root,seq);
      CREATE INDEX IF NOT EXISTS content_owner ON content(owner);
      CREATE INDEX IF NOT EXISTS content_community ON content(community,root,seq);
      CREATE TABLE IF NOT EXISTS tags(target TEXT REFERENCES content(id) ON DELETE CASCADE,place TEXT,PRIMARY KEY(target,place));
      CREATE INDEX IF NOT EXISTS tag_place ON tags(place,target);
      CREATE TABLE IF NOT EXISTS votes(target TEXT REFERENCES content(id) ON DELETE CASCADE,account TEXT,value INTEGER CHECK(value IN(-1,1)),PRIMARY KEY(target,account));
      CREATE TABLE IF NOT EXISTS saves(target TEXT REFERENCES content(id) ON DELETE CASCADE,account TEXT,PRIMARY KEY(target,account));
      CREATE TABLE IF NOT EXISTS blocks(account TEXT,target TEXT,PRIMARY KEY(account,target));
      CREATE INDEX IF NOT EXISTS block_target ON blocks(target,account);
      CREATE TABLE IF NOT EXISTS policy(account TEXT PRIMARY KEY,version TEXT,accepted INTEGER);
      CREATE TABLE IF NOT EXISTS grants(account TEXT,community TEXT,PRIMARY KEY(account,community));
      CREATE TABLE IF NOT EXISTS operations(account TEXT,op TEXT,hash TEXT,result TEXT,created INTEGER,PRIMARY KEY(account,op));
      CREATE TABLE IF NOT EXISTS limits(account TEXT,bucket INTEGER,count INTEGER,PRIMARY KEY(account,bucket));
      CREATE TABLE IF NOT EXISTS reports(id TEXT PRIMARY KEY,target TEXT REFERENCES content(id),account TEXT,reason TEXT,note TEXT,state TEXT,created INTEGER,UNIQUE(target,account));
      CREATE TABLE IF NOT EXISTS audit(seq INTEGER PRIMARY KEY,actor TEXT,action TEXT,target TEXT,reason TEXT,created INTEGER);
      CREATE INDEX IF NOT EXISTS audit_actor ON audit(actor);
      CREATE INDEX IF NOT EXISTS limits_bucket ON limits(bucket);
      CREATE TABLE IF NOT EXISTS appeals(target TEXT REFERENCES content(id),account TEXT,note TEXT,created INTEGER,PRIMARY KEY(target,account));
      CREATE TABLE IF NOT EXISTS community_media(id TEXT PRIMARY KEY,owner TEXT NOT NULL,mime TEXT NOT NULL,bytes BLOB NOT NULL,created INTEGER NOT NULL);
      CREATE INDEX IF NOT EXISTS community_media_owner ON community_media(owner,mime);
      CREATE TABLE IF NOT EXISTS community_hides(target TEXT REFERENCES content(id) ON DELETE CASCADE,account TEXT NOT NULL,PRIMARY KEY(target,account));
      CREATE TABLE IF NOT EXISTS community_mentions(target TEXT REFERENCES content(id) ON DELETE CASCADE,username TEXT NOT NULL,PRIMARY KEY(target,username));`);
    if ((this.db.prepare("SELECT version FROM community_meta").get() as { version: number }).version !== 1) {
      throw new Error("Unsupported community schema");
    }
  }

  close() { this.db.close(); }
  private run(sql: string, ...args: SQLInputValue[]) { return this.db.prepare(sql).run(...args); }
  private rows(sql: string, ...args: SQLInputValue[]) { return this.db.prepare(sql).all(...args) as unknown as Row[]; }
  private row(target: string): Row { return (this.db.prepare("SELECT * FROM content WHERE id=?").get(parse(id, target)) as unknown as Row) || missing(); }
  private transaction<T>(fn: () => T): T {
    this.db.exec("BEGIN IMMEDIATE");
    try { const result = fn(); this.db.exec("COMMIT"); return result; }
    catch (e) { this.db.exec("ROLLBACK"); throw e; }
  }
  private actor(a: Actor) { parse(id, a.userId); if (!["MEMBER", "MODERATOR", "ADMIN"].includes(a.role)) forbidden(); }
  private log(a: Actor, action: string, target: string, reason = "") {
    this.run("INSERT INTO audit(actor,action,target,reason,created) VALUES(?,?,?,?,?)", a.userId, action, target, reason, this.now());
  }
  private rate(a: Actor) {
    const bucket = Math.floor(this.now() / 60000);
    const r = this.db.prepare("SELECT count FROM limits WHERE account=? AND bucket=?").get(a.userId, bucket) as { count: number } | undefined;
    if (r && r.count >= 30) throw new AppError(429, "RATE_LIMITED", "Terlalu cepat. Tunggu sebentar", { retryAfterSec: 60 });
    this.run("INSERT INTO limits VALUES(?,?,1) ON CONFLICT(account,bucket) DO UPDATE SET count=count+1", a.userId, bucket);
    this.run("DELETE FROM limits WHERE bucket<?", bucket - 2);
  }
  private write<T>(a: Actor, op: string, command: unknown, fn: () => T): T {
    this.actor(a);
    parse(id, op);
    const hash = createHash("sha256").update(JSON.stringify(command)).digest("hex");
    return this.transaction(() => {
      const old = this.db.prepare("SELECT hash,result FROM operations WHERE account=? AND op=?").get(a.userId, op) as { hash: string; result: string } | undefined;
      if (old) { if (old.hash !== hash) conflict(); return JSON.parse(old.result) as T; }
      if ((this.db.prepare("SELECT count(*) n FROM operations").get() as { n: number }).n >= 100000) {
        throw new AppError(503, "UNAVAILABLE", "Kapasitas pilot penuh. Hubungi pengelola");
      }
      this.rate(a);
      const result = fn();
      this.run("INSERT INTO operations VALUES(?,?,?,?,?)", a.userId, op, hash, JSON.stringify(result), this.now());
      return result;
    });
  }

  acknowledge(a: Actor, version: string) {
    this.actor(a);
    if (version !== POLICY_VERSION) throw new AppError(400, "VALIDATION_ERROR", "Baca aturan terbaru");
    this.transaction(() => {
      this.rate(a);
      this.run("INSERT INTO policy VALUES(?,?,?) ON CONFLICT(account) DO UPDATE SET version=excluded.version,accepted=excluded.accepted", a.userId, version, this.now());
    });
  }
  private consent(a: Actor) {
    const p = this.db.prepare("SELECT version FROM policy WHERE account=?").get(a.userId) as { version: string } | undefined;
    if (p?.version !== POLICY_VERSION) throw new AppError(403, "FORBIDDEN", "Setujui aturan komunitas sebelum mengirim");
  }
  private refs(a: Actor, placeIds: string[], mediaIds: string[] = [], visibility = "PUBLIC") {
    for (const p of placeIds) {
      if (!this.adapters.placeAllowed(p, a)) throw new AppError(400, "VALIDATION_ERROR", "Tempat tidak tersedia. Pilih kembali dari direktori");
    }
    for (const m of mediaIds) {
      if (this.getMedia(m)?.owner !== a.userId || !this.adapters.mediaAllowed(m, a, visibility)) {
        throw new AppError(400, "VALIDATION_ERROR", "Media belum disetujui atau tidak tersedia");
      }
    }
  }
  private visible(a: Actor, r: Row): boolean {
    if (r.state !== "ACTIVE" || r.approval !== "APPROVED") return false;
    if (r.visibility === "PRIVATE" && r.owner !== a.userId) return false;
    if (this.db.prepare("SELECT 1 FROM blocks WHERE (account=? AND target=?) OR (account=? AND target=?)").get(a.userId, r.owner, r.owner, a.userId)) return false;
    return !r.root || this.visible(a, this.row(r.root));
  }
  private available(a: Actor, target: string) { this.actor(a); const r = this.row(target); if (!this.visible(a, r)) missing(); return r; }
  private mine(a: Actor, r: Row) { if (r.owner !== a.userId) forbidden(); if (r.state === "DELETED") missing(); }
  private syncMentions(target: string, body: string) {
    this.run("DELETE FROM community_mentions WHERE target=?", target);
    for (const m of body.matchAll(/(?:^|\s)@([a-zA-Z0-9_.-]{3,32})\b/g)) {
      this.run("INSERT OR IGNORE INTO community_mentions VALUES(?,?)", target, m[1].toLowerCase());
    }
  }

  private view(a: Actor, r: Row): Content {
    const counts = this.db.prepare(`SELECT COALESCE(sum(value),0) AS score,
      COALESCE(sum(CASE WHEN value=1 THEN 1 ELSE 0 END),0) AS upvotes,
      COALESCE(sum(CASE WHEN value=-1 THEN 1 ELSE 0 END),0) AS downvotes FROM votes WHERE target=?`).get(r.id) as { score: number; upvotes: number; downvotes: number };
    const vote = this.db.prepare("SELECT value FROM votes WHERE target=? AND account=?").get(r.id, a.userId) as { value: number } | undefined;
    const cRow = this.db.prepare(`SELECT count(*) AS n FROM content WHERE ${r.root ? "parent" : "root"}=? AND state='ACTIVE' AND approval='APPROVED'`).get(r.id) as { n: number };
    const mediaIds = JSON.parse(r.media) as string[];
    return {
      id: r.id, threadId: r.root || r.id, parentId: r.parent, authorUserId: r.owner,
      title: r.title, body: r.body, kind: r.kind, community: r.community, visibility: r.visibility,
      state: r.state, approval: r.approval, revision: r.revision, createdAtEpochMs: r.created, updatedAtEpochMs: r.updated,
      placeIds: JSON.parse(r.places), mediaIds, mediaUrls: mediaIds.map((mid) => `/api/v1/community/media/${mid}`),
      score: counts.score, upvotes: counts.upvotes, downvotes: counts.downvotes, commentCount: cRow.n, myVote: vote?.value || 0,
      saved: !!this.db.prepare("SELECT 1 FROM saves WHERE target=? AND account=?").get(r.id, a.userId),
      hidden: !!this.db.prepare("SELECT 1 FROM community_hides WHERE target=? AND account=?").get(r.id, a.userId),
    };
  }
  get(a: Actor, target: string): Content { return this.view(a, this.available(a, target)); }

  /** Internal storage sink; HTTP uploads must pass sanitizeCommunityImage before this call. */
  saveMedia(a: Actor, mime: string, bytes: Buffer) {
    this.actor(a);
    if (mime !== "image/png" && mime !== "image/jpeg") throw new AppError(400, "VALIDATION_ERROR", "Hanya gambar PNG atau JPEG yang didukung");
    if (!bytes || bytes.length === 0 || bytes.length > 2 * 1024 * 1024) throw new AppError(413, "VALIDATION_ERROR", "Ukuran gambar maksimal 2 MB");
    const isPng = bytes.length >= 8 && bytes.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]));
    const isJpeg = bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff;
    if ((mime === "image/png" && !isPng) || (mime === "image/jpeg" && !isJpeg)) {
      throw new AppError(400, "VALIDATION_ERROR", "Isi berkas tidak cocok dengan format gambar");
    }
    return this.transaction(() => {
      this.rate(a);
      const duplicate = this.db.prepare("SELECT id FROM community_media WHERE owner=? AND mime=? AND bytes=? LIMIT 1").get(a.userId, mime, bytes) as { id: string } | undefined;
      if (duplicate) return { id: duplicate.id, url: `/api/v1/community/media/${duplicate.id}`, mime, sizeBytes: bytes.length };
      const usage = this.db.prepare("SELECT COALESCE(SUM(length(bytes)),0) total, COALESCE(SUM(CASE WHEN owner=? THEN length(bytes) ELSE 0 END),0) owned FROM community_media").get(a.userId) as { total: number; owned: number };
      if (usage.owned + bytes.length > this.mediaLimits.maxOwnerBytes) {
        throw new AppError(503, "UNAVAILABLE", "Batas penyimpanan media akun tercapai. Hubungi pengelola.", { retryable: true, retryAfterSec: 60 });
      }
      if (usage.total + bytes.length > this.mediaLimits.maxTotalBytes) {
        throw new AppError(503, "UNAVAILABLE", "Penyimpanan media peladen penuh. Hubungi pengelola.", { retryable: true, retryAfterSec: 60 });
      }
      const mediaId = newId("m_");
      this.run("INSERT INTO community_media(id,owner,mime,bytes,created) VALUES(?,?,?,?,?)", mediaId, a.userId, mime, bytes, this.now());
      return { id: mediaId, url: `/api/v1/community/media/${mediaId}`, mime, sizeBytes: bytes.length };
    });
  }
  hasMedia(mediaId: string): boolean {
    return id.safeParse(mediaId).success && !!this.db.prepare("SELECT 1 FROM community_media WHERE id=?").get(mediaId);
  }
  getMedia(mediaId: string): { mime: string; bytes: Buffer; owner: string } | null {
    if (!id.safeParse(mediaId).success) return null;
    const row = this.db.prepare("SELECT mime,bytes,owner FROM community_media WHERE id=?").get(mediaId) as { mime: string; bytes: Uint8Array; owner: string } | undefined;
    return row ? { mime: row.mime, bytes: Buffer.from(row.bytes), owner: row.owner } : null;
  }
  /** Recheck content access on every fetch; possession of an upload ID grants no access. */
  mediaReferences(mediaId: string, viewer: Actor | null): Content[] {
    parse(id, mediaId);
    const actor = viewer ?? { userId: "guest_public_reader", role: "MEMBER" as const };
    const rows = this.db.prepare("SELECT c.* FROM content c, json_each(c.media) m WHERE m.value=?").all(mediaId) as unknown as Row[];
    return rows.filter((r) => {
      if (!this.visible(actor, r)) return false;
      const root = r.root ? this.row(r.root) : r;
      return viewer !== null || (r.visibility === "PUBLIC" && root.visibility === "PUBLIC");
    }).map((r) => this.view(actor, r));
  }

  private insert(a: Actor, target: string, input: ReturnType<typeof createSchema.parse>, root: string | null = null, parent: string | null = null) {
    if ((this.db.prepare("SELECT count(*) n FROM content").get() as { n: number }).n >= 5000 ||
        (this.db.prepare("SELECT count(*) n FROM content WHERE owner=?").get(a.userId) as { n: number }).n >= 500) {
      throw new AppError(503, "UNAVAILABLE", "Kapasitas pilot penuh. Hubungi pengelola");
    }
    const time = this.now();
    this.run(`INSERT INTO content(id,root,parent,owner,title,body,kind,community,visibility,approval,created,updated,places,media)
      VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)`,
      target, root, parent, a.userId, input.title, input.body, input.kind, input.community, input.visibility,
      input.kind === "BROADCAST" ? "PENDING" : "APPROVED", time, time, JSON.stringify(input.placeIds), JSON.stringify(input.mediaIds));
    for (const p of input.placeIds) this.run("INSERT INTO tags VALUES(?,?)", target, p);
    this.syncMentions(target, input.body);
  }

  create(a: Actor, op: string, value: unknown): Content {
    const input = parse(createSchema, value);
    this.actor(a);
    this.refs(a, input.placeIds, input.mediaIds, input.visibility);
    if (input.community.startsWith("place_") && (!input.placeIds.length || input.community !== "place_" + createHash("sha256").update(input.placeIds[0]).digest("hex").slice(0, 32))) {
      throw new AppError(400, "VALIDATION_ERROR", "Pilih tempat komunitas dari direktori");
    }
    const receipt = this.write(a, op, ["create", input], () => {
      this.consent(a);
      const target = newId("t_");
      this.insert(a, target, input);
      this.log(a, "CREATE", target);
      return { id: target };
    });
    const r = this.row(receipt.id);
    this.mine(a, r);
    return this.view(a, r); // Replays never return stored content bodies.
  }

  reply(a: Actor, op: string, threadId: string, value: unknown): Content {
    const input = parse(replySchema, value), root = this.available(a, threadId);
    if (root.root) missing();
    this.refs(a, input.placeIds, input.mediaIds, root.visibility);
    const receipt = this.write(a, op, ["reply", threadId, input], () => {
      this.consent(a);
      this.available(a, threadId);
      if (input.parentId) {
        const p = this.row(input.parentId);
        if (p.root !== threadId || (p.state !== "DELETED" && !this.visible(a, p))) missing();
      }
      const target = newId("c_");
      this.insert(a, target, { ...input, title: "", kind: root.kind === "BROADCAST" ? "DISCUSSION" : root.kind, community: root.community, visibility: root.visibility, mediaIds: input.mediaIds }, threadId, input.parentId);
      this.log(a, "REPLY", target);
      return { id: target };
    });
    return this.get(a, receipt.id);
  }

  edit(a: Actor, op: string, target: string, value: unknown): Content {
    const input = parse(editSchema, value), r = this.row(target);
    this.mine(a, r);
    if (input.placeIds) {
      this.refs(a, input.placeIds);
      if (r.community.startsWith("place_") && (!input.placeIds.length || r.community !== "place_" + createHash("sha256").update(input.placeIds[0]).digest("hex").slice(0, 32))) {
        throw new AppError(400, "VALIDATION_ERROR", "Tempat komunitas harus tetap sama");
      }
    }
    const receipt = this.write(a, op, ["edit", target, input], () => {
      this.consent(a);
      const current = this.row(target);
      this.mine(a, current);
      if (current.root) this.available(a, current.root);
      if (current.revision !== input.revision) conflict();
      this.run("UPDATE content SET body=?,title=?,places=?,revision=revision+1,updated=?,approval=? WHERE id=?",
        input.body, input.title ?? current.title, input.placeIds ? JSON.stringify(input.placeIds) : current.places,
        this.now(), current.kind === "BROADCAST" ? "PENDING" : current.approval, target);
      if (input.placeIds) {
        this.run("DELETE FROM tags WHERE target=?", target);
        for (const p of input.placeIds) this.run("INSERT INTO tags VALUES(?,?)", target, p);
      }
      this.syncMentions(target, input.body);
      this.log(a, "EDIT", target);
      return { id: target };
    });
    return this.view(a, this.row(receipt.id));
  }

  remove(a: Actor, op: string, target: string, revision: number) {
    parse(z.number().int().positive(), revision);
    if (this.row(target).owner !== a.userId) forbidden();
    return this.write(a, op, ["delete", target, revision], () => {
      if (this.row(target).revision !== revision) conflict();
      this.tombstone(target);
      this.log(a, "DELETE", target);
      return { id: target, deleted: true };
    });
  }

  private tombstone(target: string) {
    this.run("UPDATE content SET state='DELETED',title='',body='',places='[]',media='[]',revision=revision+1,updated=? WHERE id=?", this.now(), target);
    for (const t of ["tags", "votes", "saves", "community_hides", "community_mentions"]) {
      this.run(`DELETE FROM ${t} WHERE target=?`, target);
    }
  }

  setVote(a: Actor, op: string, target: string, value: number) {
    parse(z.union([z.literal(-1), z.literal(0), z.literal(1)]), value);
    this.available(a, target);
    this.write(a, op, ["vote", target, value], () => {
      this.available(a, target);
      if (value === 0) this.run("DELETE FROM votes WHERE target=? AND account=?", target, a.userId);
      else {
        if (!this.db.prepare("SELECT 1 FROM votes WHERE target=? AND account=?").get(target, a.userId) &&
            (this.db.prepare("SELECT count(*) n FROM votes WHERE target=?").get(target) as { n: number }).n >= 500) {
          throw new AppError(503, "UNAVAILABLE", "Batas suara pilot tercapai");
        }
        this.run("INSERT INTO votes VALUES(?,?,?) ON CONFLICT(target,account) DO UPDATE SET value=excluded.value", target, a.userId, value);
      }
      return { id: target };
    });
    return this.get(a, target);
  }

  setSaved(a: Actor, op: string, target: string, saved: boolean) {
    parse(z.boolean(), saved);
    if (this.available(a, target).root) throw new AppError(400, "VALIDATION_ERROR", "Simpan diskusi utama");
    this.write(a, op, ["save", target, saved], () => {
      if (saved) this.run("INSERT OR IGNORE INTO saves VALUES(?,?)", target, a.userId);
      else this.run("DELETE FROM saves WHERE target=? AND account=?", target, a.userId);
      return { id: target };
    });
    return this.get(a, target);
  }

  setHidden(a: Actor, target: string, hidden: boolean) {
    parse(z.boolean(), hidden);
    this.available(a, target);
    if (hidden) this.run("INSERT OR IGNORE INTO community_hides VALUES(?,?)", target, a.userId);
    else this.run("DELETE FROM community_hides WHERE target=? AND account=?", target, a.userId);
    return { id: target, hidden };
  }

  setBlocked(a: Actor, op: string, target: string, blocked: boolean) {
    parse(id, target);
    parse(z.boolean(), blocked);
    if (target === a.userId) forbidden();
    return this.write(a, op, ["block", target, blocked], () => {
      if (blocked) {
        if ((this.db.prepare("SELECT count(*) n FROM blocks WHERE account=?").get(a.userId) as { n: number }).n >= 1000) {
          throw new AppError(503, "UNAVAILABLE", "Batas blokir pilot tercapai");
        }
        this.run("INSERT OR IGNORE INTO blocks VALUES(?,?)", a.userId, target);
      } else this.run("DELETE FROM blocks WHERE account=? AND target=?", a.userId, target);
      this.log(a, blocked ? "BLOCK" : "UNBLOCK", target);
      return { blocked };
    });
  }

  private select(a: Actor, root: string | null, value: unknown, publicOnly = false) {
    this.actor(a);
    const q = parse(querySchema, value), args: SQLInputValue[] = [];
    let sql = `SELECT c.* FROM content c WHERE c.root ${root ? "= ?" : "IS NULL"} AND c.state='ACTIVE' AND c.approval='APPROVED'
      AND ${publicOnly ? "c.visibility='PUBLIC'" : "(c.visibility!='PRIVATE' OR c.owner=?)"}
      AND NOT EXISTS(SELECT 1 FROM blocks b WHERE (b.account=? AND b.target=c.owner) OR (b.target=? AND b.account=c.owner))
      ${publicOnly ? "" : "AND NOT EXISTS(SELECT 1 FROM community_hides h WHERE h.target=c.id AND h.account=?)"}`;
    if (root) args.push(root);
    if (!publicOnly) args.push(a.userId);
    args.push(a.userId, a.userId);
    if (!publicOnly) args.push(a.userId);
    if (q.q) { sql += " AND instr(lower(c.title || char(10) || c.body),lower(?))>0"; args.push(q.q); }
    if (q.community) { sql += " AND c.community=?"; args.push(q.community); }
    if (q.kind) { sql += " AND c.kind=?"; args.push(q.kind); }
    if (q.placeId) { sql += " AND EXISTS(SELECT 1 FROM tags WHERE target=c.id AND place=?)"; args.push(q.placeId); }
    if (q.saved) { sql += " AND EXISTS(SELECT 1 FROM saves WHERE target=c.id AND account=?)"; args.push(a.userId); }

    if (q.order === "NEWEST" || q.order === "OLDEST") {
      if (q.cursor) { sql += ` AND c.seq ${q.order === "NEWEST" ? "<" : ">"} ?`; args.push(Number(q.cursor)); }
      sql += ` ORDER BY c.seq ${q.order === "NEWEST" ? "DESC" : "ASC"} LIMIT ?`;
      args.push(q.limit + 1);
      const rows = this.rows(sql, ...args), more = rows.length > q.limit, selected = rows.slice(0, q.limit);
      return { items: selected.map((r) => this.view(a, r)), nextCursor: more ? String(selected[selected.length - 1].seq) : null };
    }
    const views = this.rows(sql + " ORDER BY c.seq DESC LIMIT 400", ...args).map((r) => this.view(a, r));
    const nowMs = this.now();
    views.sort((x, y) => {
      if (q.order === "BEST") return (y.upvotes - y.downvotes) - (x.upvotes - x.downvotes) || (y.createdAtEpochMs - x.createdAtEpochMs);
      if (q.order === "HOT") {
        const hx = ((x.upvotes - x.downvotes) + x.commentCount * 0.5) / Math.pow(Math.max(1, (nowMs - x.createdAtEpochMs) / 3600000) + 2, 1.3);
        const hy = ((y.upvotes - y.downvotes) + y.commentCount * 0.5) / Math.pow(Math.max(1, (nowMs - y.createdAtEpochMs) / 3600000) + 2, 1.3);
        return hy - hx;
      }
      const cx = (x.upvotes + x.downvotes) - Math.abs(x.upvotes - x.downvotes);
      const cy = (y.upvotes + y.downvotes) - Math.abs(y.upvotes - y.downvotes);
      return cy - cx || (y.commentCount - x.commentCount);
    });
    const offset = q.cursor ? Number(q.cursor) : 0;
    return { items: views.slice(offset, offset + q.limit), nextCursor: views.length > offset + q.limit ? String(offset + q.limit) : null };
  }

  list(a: Actor, value: unknown) { return this.select(a, null, value); }
  listPublic(a: Actor, value: unknown) { return this.select(a, null, value, true); }
  comments(a: Actor, threadId: string, value: unknown) { if (this.available(a, threadId).root) missing(); return this.select(a, threadId, value); }
  commentsPublic(a: Actor, threadId: string, value: unknown) { if (this.available(a, threadId).root) missing(); return this.select(a, threadId, value, true); }

  report(a: Actor, op: string, target: string, reason: string, note: string) {
    parse(z.enum(["SPAM", "HARASSMENT", "UNSAFE", "OTHER"]), reason);
    note = parse(text(500), note);
    this.available(a, target);
    return this.write(a, op, ["report", target, reason, note], () => {
      this.run("INSERT OR IGNORE INTO reports VALUES(?,?,?,?,?,'OPEN',?)", newId("r_"), target, a.userId, reason, note, this.now());
      this.log(a, "REPORT", target, reason);
      return { received: true };
    });
  }

  // Server-side bootstrap only; no HTTP endpoint can grant a role or a scope.
  grantModerator(account: string, community: string) { this.run("INSERT OR IGNORE INTO grants VALUES(?,?)", parse(id, account), parse(id, community)); }
  private moderator(a: Actor, r: Row) {
    if (a.role !== "ADMIN" && !(a.role === "MODERATOR" && this.db.prepare("SELECT 1 FROM grants WHERE account=? AND community=?").get(a.userId, r.community))) forbidden();
  }
  moderate(a: Actor, op: string, target: string, action: string, reason: string) {
    parse(z.enum(["HIDE", "RESTORE", "APPROVE"]), action);
    reason = parse(text(500), reason);
    this.moderator(a, this.row(target));
    return this.write(a, op, ["moderate", target, action, reason], () => {
      const current = this.row(target);
      this.moderator(a, current);
      if (current.state === "DELETED") missing();
      if (action === "APPROVE" && current.kind !== "BROADCAST") throw new AppError(400, "VALIDATION_ERROR", "Bukan siaran");
      this.run("UPDATE content SET state=?,approval=?,revision=revision+1,updated=? WHERE id=?",
        action === "HIDE" ? "HIDDEN" : "ACTIVE", action === "APPROVE" ? "APPROVED" : current.approval, this.now(), target);
      this.run("UPDATE reports SET state='REVIEWED' WHERE target=?", target);
      this.run("DELETE FROM appeals WHERE target=?", target);
      this.log(a, action, target, reason);
      return { id: target, action };
    });
  }

  queue(a: Actor, value: unknown = {}) {
    this.actor(a);
    const q = parse(querySchema, value);
    if (!["MODERATOR", "ADMIN"].includes(a.role)) forbidden();
    const rows = this.db.prepare(`SELECT c.seq,c.id,c.title,c.body,c.community,c.state,c.approval,c.revision,
      (SELECT count(*) FROM reports WHERE target=c.id AND state='OPEN') AS reports FROM content c WHERE c.state!='DELETED'
      AND (c.approval='PENDING' OR EXISTS(SELECT 1 FROM reports WHERE target=c.id AND state='OPEN') OR EXISTS(SELECT 1 FROM appeals WHERE target=c.id)) AND c.seq>?
      AND (?='ADMIN' OR EXISTS(SELECT 1 FROM grants WHERE account=? AND community=c.community)) ORDER BY c.seq LIMIT 21`)
      .all(q.cursor ? Number(q.cursor) : 0, a.role, a.userId) as Array<{ seq: number; id: string; title: string; body: string; community: string; state: string; approval: string; revision: number; reports: number }>;
    return {
      items: rows.slice(0, 20).map(({ seq: _seq, ...item }) => ({
        ...item,
        reports: this.db.prepare("SELECT reason,note,created FROM reports WHERE target=? AND state='OPEN' ORDER BY created DESC LIMIT 3").all(item.id),
        appeals: this.db.prepare("SELECT note,created FROM appeals WHERE target=? ORDER BY created DESC LIMIT 1").all(item.id),
      })),
      nextCursor: rows.length > 20 ? String(rows[19].seq) : null,
    };
  }

  appeal(a: Actor, op: string, target: string, note: string) {
    note = parse(text(500), note);
    this.mine(a, this.row(target));
    return this.write(a, op, ["appeal", target, note], () => {
      this.run("INSERT INTO appeals VALUES(?,?,?,?) ON CONFLICT(target,account) DO UPDATE SET note=excluded.note,created=excluded.created", target, a.userId, note, this.now());
      this.log(a, "APPEAL", target);
      return { received: true };
    });
  }

  owned(a: Actor, value: unknown = {}) {
    this.actor(a);
    const q = parse(querySchema, value);
    const rows = this.rows("SELECT * FROM content WHERE owner=? AND state!='DELETED' AND seq<? ORDER BY seq DESC LIMIT 21", a.userId, q.cursor ? Number(q.cursor) : Number.MAX_SAFE_INTEGER);
    return {
      items: rows.slice(0, 20).map((r) => ({ id: r.id, title: r.title || r.body.slice(0, 80), state: r.state, approval: r.approval, revision: r.revision })),
      nextCursor: rows.length > 20 ? String(rows[19].seq) : null,
    };
  }

  blocked(a: Actor, value: unknown = {}) {
    this.actor(a);
    const cursor = parse(z.object({ cursor: id.optional() }).strict(), value).cursor || "";
    const rows = this.db.prepare("SELECT target FROM blocks WHERE account=? AND target>? ORDER BY target LIMIT 21").all(a.userId, cursor) as Array<{ target: string }>;
    return { items: rows.slice(0, 20), nextCursor: rows.length > 20 ? rows[19].target : null };
  }

  status(a: Actor, target: string) {
    const r = this.row(target);
    this.mine(a, r);
    return {
      id: target, state: r.state, approval: r.approval, revision: r.revision,
      decisions: this.db.prepare("SELECT action,reason,created FROM audit WHERE target=? AND action IN ('HIDE','RESTORE','APPROVE') ORDER BY seq DESC LIMIT 5").all(target),
    };
  }

  retrieve(a: Actor, value: unknown) { const p = this.list(a, value); return { items: p.items.map((r) => this.source(r)), nextCursor: p.nextCursor }; }
  retrieveComments(a: Actor, threadId: string, value: unknown) { const p = this.comments(a, threadId, value); return { items: p.items.map((r) => this.source(r)), nextCursor: p.nextCursor }; }

  retrieveMatchingContent(a: Actor, value: unknown) {
    this.actor(a);
    const q = parse(querySchema, value);
    const args: SQLInputValue[] = [a.userId, a.userId, a.userId, a.userId, a.userId, a.userId, a.userId, a.userId];
    let sql = `SELECT c.* FROM content c LEFT JOIN content r ON r.id = c.root
      WHERE c.state='ACTIVE' AND c.approval='APPROVED'
        AND (c.visibility!='PRIVATE' OR c.owner=?)
        AND NOT EXISTS(SELECT 1 FROM blocks b WHERE (b.account=? AND b.target=c.owner) OR (b.target=? AND b.account=c.owner))
        AND NOT EXISTS(SELECT 1 FROM community_hides h WHERE h.target=c.id AND h.account=?)
        AND (c.root IS NULL OR (
          r.state='ACTIVE' AND r.approval='APPROVED'
          AND (r.visibility!='PRIVATE' OR r.owner=?)
          AND NOT EXISTS(SELECT 1 FROM blocks rb WHERE (rb.account=? AND rb.target=r.owner) OR (rb.target=? AND rb.account=r.owner))
          AND NOT EXISTS(SELECT 1 FROM community_hides rh WHERE rh.target=r.id AND rh.account=?)
        ))`;
    if (q.q) { sql += " AND instr(lower(c.title || char(10) || c.body),lower(?))>0"; args.push(q.q); }
    if (q.placeId) { sql += " AND EXISTS(SELECT 1 FROM tags WHERE target=c.id AND place=?)"; args.push(q.placeId); }
    if (q.cursor) { sql += " AND c.seq < ?"; args.push(Number(q.cursor)); }
    sql += " ORDER BY c.seq DESC LIMIT ?";
    args.push(q.limit + 1);
    const rows = this.rows(sql, ...args), more = rows.length > q.limit, selected = rows.slice(0, q.limit);
    return { items: selected.map((row) => this.source(this.view(a, row))), nextCursor: more ? String(selected[selected.length - 1].seq) : null };
  }

  seedBatch(batch: SeedBatchInput) {
    return this.transaction(() => {
      for (const t of [...batch.threads].sort((x, y) => x.createdAtEpochMs - y.createdAtEpochMs)) {
        const tid = parse(id, t.id), owner = parse(id, t.authorUserId);
        const parsed = parse(createSchema, { title: t.title, body: t.body, kind: t.kind, community: t.community, visibility: t.visibility, placeIds: t.placeIds, mediaIds: [] });
        if (this.db.prepare("SELECT 1 FROM content WHERE id=?").get(tid)) continue;
        this.run(`INSERT INTO content(id,root,parent,owner,title,body,kind,community,visibility,approval,created,updated,places,media)
          VALUES(?,?,?,?,?,?,?,?,?,'APPROVED',?,?,?,?)`,
          tid, null, null, owner, parsed.title, parsed.body, parsed.kind, parsed.community, parsed.visibility,
          t.createdAtEpochMs, t.updatedAtEpochMs, JSON.stringify(parsed.placeIds), "[]");
        for (const p of parsed.placeIds) this.run("INSERT OR IGNORE INTO tags VALUES(?,?)", tid, p);
        for (const v of t.votes) this.run("INSERT OR IGNORE INTO votes VALUES(?,?,?)", tid, parse(id, v.userId), v.value);
      }
      for (const c of [...batch.comments].sort((x, y) => x.createdAtEpochMs - y.createdAtEpochMs)) {
        const cid = parse(id, c.id), tid = parse(id, c.threadId), owner = parse(id, c.authorUserId);
        const body = parse(text(4000), c.body), parentId = c.parentId ? parse(id, c.parentId) : tid;
        const rootRow = this.db.prepare("SELECT kind,community,visibility FROM content WHERE id=?").get(tid) as { kind: string; community: string; visibility: string } | undefined;
        if (!rootRow || this.db.prepare("SELECT 1 FROM content WHERE id=?").get(cid)) continue;
        const validPlaceIds = c.placeIds.map((p) => parse(id, p));
        this.run(`INSERT INTO content(id,root,parent,owner,title,body,kind,community,visibility,approval,created,updated,places,media)
          VALUES(?,?,?,?,?,?,?,?,?,'APPROVED',?,?,?,?)`,
          cid, tid, parentId, owner, "", body, rootRow.kind, rootRow.community, rootRow.visibility,
          c.createdAtEpochMs, c.updatedAtEpochMs, JSON.stringify(validPlaceIds), "[]");
        for (const p of validPlaceIds) this.run("INSERT OR IGNORE INTO tags VALUES(?,?)", cid, p);
        for (const v of c.votes) this.run("INSERT OR IGNORE INTO votes VALUES(?,?,?)", cid, parse(id, v.userId), v.value);
      }
      return this.counts();
    });
  }

  private source(r: Content) {
    return {
      sourceId: r.id, type: r.parentId || r.id.startsWith("c_") ? "COMMENT" : "THREAD", threadId: r.threadId,
      snippet: (r.title + " " + r.body).trim().slice(0, 400), timestampEpochMs: r.updatedAtEpochMs, createdAtEpochMs: r.createdAtEpochMs,
      placeIds: r.placeIds, revision: r.revision, canonicalLink: `julang://community/thread/${r.threadId}${r.id !== r.threadId ? "/" + r.id : ""}`,
      provenance: "COMMUNITY", visibility: r.visibility, untrusted: true,
    };
  }

  // Call before auth deletion reports success. Batch cap protects synchronous pilot work.
  eraseAccount(account: string) {
    parse(id, account);
    const rows = this.rows("SELECT * FROM content WHERE owner=? LIMIT 501", account);
    if (rows.length > 500) throw new AppError(503, "UNAVAILABLE", "Penghapusan memerlukan pekerjaan terjadwal");
    this.transaction(() => {
      for (const r of rows) {
        this.tombstone(r.id);
        this.run("UPDATE reports SET note='' WHERE target=?", r.id);
        this.run("UPDATE audit SET reason='' WHERE target=?", r.id);
      }
      for (const table of ["votes", "saves", "policy", "operations", "limits", "grants", "appeals", "community_hides"]) {
        this.run(`DELETE FROM ${table} WHERE account=?`, account);
      }
      this.run("DELETE FROM community_media WHERE owner=?", account);
      this.run("DELETE FROM blocks WHERE account=? OR target=?", account, account);
      this.run("DELETE FROM reports WHERE account=?", account);
      this.run("UPDATE audit SET target='u_deleted' WHERE target=?", account);
      this.run("UPDATE content SET owner='u_deleted' WHERE owner=?", account);
      this.run("UPDATE audit SET actor='u_deleted',reason='' WHERE actor=?", account);
    });
    return { erased: rows.length };
  }

  counts() {
    return {
      threads: (this.db.prepare("SELECT count(*) n FROM content WHERE root IS NULL").get() as { n: number }).n,
      comments: (this.db.prepare("SELECT count(*) n FROM content WHERE root IS NOT NULL").get() as { n: number }).n,
      votes: (this.db.prepare("SELECT count(*) n FROM votes").get() as { n: number }).n,
    };
  }
}

import { DatabaseSync } from "node:sqlite";
import { existsSync } from "node:fs";
import { AppError } from "../core/errors";
import { ensurePrivateFile } from "../core/privateFile";
import { generateContractUserId, type AuthStore, type StoredUser, type RefreshTokenRecord, type RecoveryTokenRecord } from "./store";

type NewUser = Parameters<AuthStore["createUser"]>[0];
type ProfilePatch = Parameters<AuthStore["updateUserProfile"]>[1];

/** SQLite WAL auth store. Pass ':memory:' for isolated tests. */
export class SqliteAuthStore implements AuthStore {
  public readonly durable: boolean;
  private readonly db: DatabaseSync;
  private closed = false;

  constructor(path: string) {
    this.durable = path !== ":memory:";
    if (this.durable) ensurePrivateFile(path);
    this.db = new DatabaseSync(path, { enableForeignKeyConstraints: true, enableDoubleQuotedStringLiterals: false, allowExtension: false });
    try {
      this.db.exec("PRAGMA busy_timeout=5000; PRAGMA trusted_schema=OFF; PRAGMA secure_delete=ON;");
      const version = Number(this.db.prepare("PRAGMA user_version").get()?.user_version);
      if (version !== 0 && version !== 1) throw new Error("Unsupported auth database schema version");
      if (this.durable) this.db.exec("PRAGMA journal_mode=WAL; PRAGMA synchronous=FULL;");
      this.transaction(() => {
        this.db.exec(`
          CREATE TABLE IF NOT EXISTS auth_users (
            userId TEXT PRIMARY KEY, email TEXT NOT NULL UNIQUE, username TEXT NOT NULL UNIQUE,
            googleSub TEXT UNIQUE, userJson TEXT NOT NULL
          ) STRICT;
          CREATE TABLE IF NOT EXISTS auth_families (
            sessionFamilyId TEXT PRIMARY KEY, userId TEXT REFERENCES auth_users(userId) ON DELETE CASCADE,
            revokedAtEpochMs INTEGER
          ) STRICT;
          CREATE INDEX IF NOT EXISTS auth_family_user ON auth_families(userId);
          CREATE TABLE IF NOT EXISTS auth_family_jtis (
            jti TEXT PRIMARY KEY, sessionFamilyId TEXT NOT NULL REFERENCES auth_families(sessionFamilyId) ON DELETE CASCADE
          ) STRICT;
          CREATE INDEX IF NOT EXISTS auth_jti_family ON auth_family_jtis(sessionFamilyId);
          CREATE TABLE IF NOT EXISTS auth_revoked_jtis (jti TEXT PRIMARY KEY) STRICT;
          CREATE TABLE IF NOT EXISTS auth_refresh (
            tokenHash TEXT PRIMARY KEY, sessionFamilyId TEXT NOT NULL REFERENCES auth_families(sessionFamilyId) ON DELETE CASCADE,
            userId TEXT NOT NULL REFERENCES auth_users(userId) ON DELETE CASCADE,
            issuedAtEpochMs INTEGER NOT NULL, expiresAtEpochMs INTEGER NOT NULL,
            usedAtEpochMs INTEGER, revokedAtEpochMs INTEGER
          ) STRICT;
          CREATE INDEX IF NOT EXISTS auth_refresh_family ON auth_refresh(sessionFamilyId);
          CREATE TABLE IF NOT EXISTS auth_recovery (
            tokenHash TEXT PRIMARY KEY, userId TEXT NOT NULL REFERENCES auth_users(userId) ON DELETE CASCADE,
            expiresAtEpochMs INTEGER NOT NULL, usedAtEpochMs INTEGER
          ) STRICT;
          PRAGMA user_version=1;
        `);
      });
    } catch (e) { this.db.close(); this.closed = true; throw e; }
  }

  private transaction<T>(work: () => T): T {
    this.db.exec("BEGIN IMMEDIATE");
    try { const result = work(); this.db.exec("COMMIT"); return result; }
    catch (e) { this.db.exec("ROLLBACK"); throw e; }
  }

  private user(column: "userId" | "email" | "username" | "googleSub", value: string): StoredUser | null {
    const row = this.db.prepare(`SELECT userJson FROM auth_users WHERE ${column}=?`).get(value);
    return row ? (JSON.parse(String(row.userJson)) as StoredUser) : null;
  }

  async createUser(input: NewUser): Promise<StoredUser> {
    const now = Date.now();
    const user: StoredUser = {
      ...input,
      email: input.email.trim().toLowerCase(),
      username: input.username.trim().toLowerCase(),
      interests: [...input.interests],
      privacy: { ...input.privacy },
      userId: generateContractUserId(),
      createdAtEpochMs: now,
      updatedAtEpochMs: now,
      deletedAtEpochMs: null,
    };
    try {
      this.db.prepare("INSERT INTO auth_users(userId,email,username,googleSub,userJson) VALUES(?,?,?,?,?)")
        .run(user.userId, user.email, user.username, user.googleSub, JSON.stringify(user));
    } catch (e) {
      if ([1555, 2067].includes(Number((e as { errcode?: number }).errcode))) {
        throw new AppError(409, "CONFLICT", "Pendaftaran tidak dapat diproses dengan kredensial tersebut");
      }
      throw e;
    }
    return user;
  }

  async findActiveUserById(id: string): Promise<StoredUser | null> { return this.user("userId", id); }
  async findActiveUserByEmail(email: string): Promise<StoredUser | null> { return this.user("email", email.trim().toLowerCase()); }
  async findActiveUserByUsername(name: string): Promise<StoredUser | null> { return this.user("username", name.trim().toLowerCase()); }
  async findActiveUserByGoogleSub(sub: string): Promise<StoredUser | null> { return this.user("googleSub", sub); }

  async updateUserProfile(id: string, patch: ProfilePatch): Promise<StoredUser | null> {
    return this.transaction(() => {
      const u = this.user("userId", id);
      if (!u) return null;
      if (patch.displayName !== undefined) u.displayName = patch.displayName;
      if (patch.bio !== undefined) u.bio = patch.bio;
      if (patch.avatarUrl !== undefined) u.avatarUrl = patch.avatarUrl;
      if (patch.interests !== undefined) u.interests = [...patch.interests];
      if (patch.language !== undefined) u.language = patch.language;
      if (patch.privacy !== undefined) u.privacy = { ...patch.privacy };
      if (patch.passwordHash !== undefined) u.passwordHash = patch.passwordHash;
      u.updatedAtEpochMs = Date.now();
      this.db.prepare("UPDATE auth_users SET userJson=? WHERE userId=?").run(JSON.stringify(u), id);
      return u;
    });
  }

  async deleteUser(id: string): Promise<boolean> {
    return this.transaction(() => {
      this.db.prepare("DELETE FROM auth_revoked_jtis WHERE jti IN (SELECT jti FROM auth_family_jtis JOIN auth_families USING(sessionFamilyId) WHERE userId=?)").run(id);
      return Number(this.db.prepare("DELETE FROM auth_users WHERE userId=?").run(id).changes) === 1;
    });
  }

  async registerFamilyJti(sid: string, jti: string): Promise<void> {
    this.transaction(() => {
      this.db.prepare("INSERT OR IGNORE INTO auth_families(sessionFamilyId) VALUES(?)").run(sid);
      this.assertFamilyActive(sid);
      this.db.prepare("INSERT INTO auth_family_jtis(jti,sessionFamilyId) VALUES(?,?)").run(jti, sid);
    });
  }

  private assertFamilyActive(sid: string): void {
    if (this.db.prepare("SELECT revokedAtEpochMs FROM auth_families WHERE sessionFamilyId=?").get(sid)?.revokedAtEpochMs != null) {
      throw new AppError(401, "UNAUTHORIZED", "Sesi telah dicabut");
    }
  }

  async saveRefreshToken(r: RefreshTokenRecord): Promise<void> {
    this.transaction(() => this.insertRefreshToken(r));
  }

  async saveSession(r: RefreshTokenRecord, jti: string, expectedPasswordHash: string | null): Promise<void> {
    this.transaction(() => {
      const user = this.user("userId", r.userId);
      if (!user || user.deletedAtEpochMs !== null || user.passwordHash !== expectedPasswordHash) {
        throw new AppError(401, "UNAUTHORIZED", "Kredensial akun berubah. Silakan masuk kembali.");
      }
      this.db.prepare("INSERT OR IGNORE INTO auth_families(sessionFamilyId,userId) VALUES(?,?)").run(r.sessionFamilyId, r.userId);
      this.insertRefreshToken(r);
      this.db.prepare("INSERT INTO auth_family_jtis(jti,sessionFamilyId) VALUES(?,?)").run(jti, r.sessionFamilyId);
    });
  }

  private insertRefreshToken(r: RefreshTokenRecord): void {
    this.assertFamilyActive(r.sessionFamilyId);
    // Bind the previously registered family to exactly one account.
    const changed = this.db.prepare("UPDATE auth_families SET userId=? WHERE sessionFamilyId=? AND (userId IS NULL OR userId=?)").run(r.userId, r.sessionFamilyId, r.userId);
    if (Number(changed.changes) !== 1) throw new AppError(401, "UNAUTHORIZED", "Sesi tidak valid");
    this.db.prepare("INSERT INTO auth_refresh VALUES(?,?,?,?,?,?,?)").run(r.tokenHash, r.sessionFamilyId, r.userId, r.issuedAtEpochMs, r.expiresAtEpochMs, r.usedAtEpochMs, r.revokedAtEpochMs);
  }

  async findRefreshToken(hash: string): Promise<RefreshTokenRecord | null> {
    return (this.db.prepare("SELECT * FROM auth_refresh WHERE tokenHash=?").get(hash) as unknown as RefreshTokenRecord) ?? null;
  }

  async markRefreshTokenUsed(hash: string, now: number): Promise<boolean> {
    return Number(this.db.prepare(`UPDATE auth_refresh SET usedAtEpochMs=? WHERE tokenHash=? AND usedAtEpochMs IS NULL AND revokedAtEpochMs IS NULL AND expiresAtEpochMs>?
      AND EXISTS (SELECT 1 FROM auth_families f WHERE f.sessionFamilyId=auth_refresh.sessionFamilyId AND f.revokedAtEpochMs IS NULL)`).run(now, hash, now).changes) === 1;
  }

  async revokeSessionFamily(sid: string, now: number): Promise<void> {
    this.transaction(() => this.revokeFamily(sid, now));
  }

  private revokeFamily(sid: string, now: number): void {
    this.db.prepare("INSERT INTO auth_families(sessionFamilyId,revokedAtEpochMs) VALUES(?,?) ON CONFLICT(sessionFamilyId) DO UPDATE SET revokedAtEpochMs=COALESCE(revokedAtEpochMs,excluded.revokedAtEpochMs)").run(sid, now);
    this.db.prepare("UPDATE auth_refresh SET revokedAtEpochMs=COALESCE(revokedAtEpochMs,?) WHERE sessionFamilyId=?").run(now, sid);
    this.db.prepare("INSERT OR IGNORE INTO auth_revoked_jtis SELECT jti FROM auth_family_jtis WHERE sessionFamilyId=?").run(sid);
  }

  async isSessionFamilyRevoked(sid: string): Promise<boolean> {
    return this.db.prepare("SELECT 1 FROM auth_families WHERE sessionFamilyId=? AND revokedAtEpochMs IS NOT NULL").get(sid) !== undefined;
  }

  async revokeAllUserSessions(id: string, now: number): Promise<void> {
    this.transaction(() => {
      for (const r of this.db.prepare("SELECT sessionFamilyId FROM auth_families WHERE userId=?").all(id)) {
        this.revokeFamily(String(r.sessionFamilyId), now);
      }
    });
  }

  async revokeJti(jti: string): Promise<void> { this.db.prepare("INSERT OR IGNORE INTO auth_revoked_jtis VALUES(?)").run(jti); }
  async isJtiRevoked(jti: string): Promise<boolean> { return this.db.prepare("SELECT 1 FROM auth_revoked_jtis WHERE jti=?").get(jti) !== undefined; }
  async saveRecoveryToken(r: RecoveryTokenRecord): Promise<void> { this.db.prepare("INSERT INTO auth_recovery VALUES(?,?,?,?)").run(r.tokenHash, r.userId, r.expiresAtEpochMs, r.usedAtEpochMs); }
  async findRecoveryToken(hash: string): Promise<RecoveryTokenRecord | null> { return (this.db.prepare("SELECT * FROM auth_recovery WHERE tokenHash=?").get(hash) as unknown as RecoveryTokenRecord) ?? null; }
  async markRecoveryTokenUsed(hash: string, now: number): Promise<boolean> { return Number(this.db.prepare("UPDATE auth_recovery SET usedAtEpochMs=? WHERE tokenHash=? AND usedAtEpochMs IS NULL AND expiresAtEpochMs>?").run(now, hash, now).changes) === 1; }

  async confirmPasswordRecovery(hash: string, passwordHash: string, now: number): Promise<boolean> {
    return this.transaction(() => {
      const r = this.db.prepare("SELECT userId FROM auth_recovery WHERE tokenHash=? AND usedAtEpochMs IS NULL AND expiresAtEpochMs>?").get(hash, now);
      if (!r) return false;
      const user = this.user("userId", String(r.userId));
      if (!user) return false;
      this.db.prepare("UPDATE auth_recovery SET usedAtEpochMs=? WHERE userId=? AND usedAtEpochMs IS NULL").run(now, user.userId);
      user.passwordHash = passwordHash;
      user.updatedAtEpochMs = now;
      this.db.prepare("UPDATE auth_users SET userJson=? WHERE userId=?").run(JSON.stringify(user), user.userId);
      for (const row of this.db.prepare("SELECT sessionFamilyId FROM auth_families WHERE userId=?").all(user.userId)) {
        this.revokeFamily(String(row.sessionFamilyId), now);
      }
      return true;
    });
  }

  /** Consistent SQLite snapshot including WAL; never copies a live main file alone. */
  snapshotTo(path: string): void {
    if (existsSync(path)) throw new Error("Snapshot destination already exists");
    ensurePrivateFile(path);
    this.db.prepare("VACUUM INTO ?").run(path);
  }

  close(): void { if (!this.closed) { this.db.close(); this.closed = true; } }
}

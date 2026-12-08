import crypto from "node:crypto";
import { AppError } from "../core/errors";
import type { UserRole } from "./jwt";

export type ProfileVisibility = "PUBLIC" | "AUTHENTICATED" | "PRIVATE";

export interface UserPrivacySettings {
  profileVisibility: ProfileVisibility;
  remoteAiConsent: boolean;
}

export interface StoredUser {
  userId: string;
  username: string;
  email: string;
  displayName: string;
  role: UserRole;
  badge: string | null;
  avatarUrl: string | null;
  bio: string;
  interests: string[];
  language: string;
  privacy: UserPrivacySettings;
  authProvider: "PASSWORD" | "GOOGLE";
  googleSub: string | null;
  passwordHash: string | null;
  createdAtEpochMs: number;
  updatedAtEpochMs: number;
  deletedAtEpochMs: number | null;
}

export interface SelfUserDto {
  userId: string;
  username: string;
  email: string;
  displayName: string;
  role: UserRole;
  badge: string | null;
  avatarUrl: string | null;
  bio: string;
  interests: string[];
  language: string;
  privacy: UserPrivacySettings;
  authProvider: "PASSWORD" | "GOOGLE";
  createdAtEpochMs: number;
  updatedAtEpochMs: number;
}

export interface PublicUserDto {
  userId: string;
  username: string;
  displayName: string;
  role: UserRole;
  badge: string | null;
  avatarUrl: string | null;
  bio: string;
  interests: string[];
  createdAtEpochMs: number;
}

export interface AccountRefDto {
  userId: string;
  role: UserRole;
  guest: false;
  sessionContextId: string;
  displayName: string;
}

export interface RefreshTokenRecord {
  tokenHash: string;
  sessionFamilyId: string;
  userId: string;
  issuedAtEpochMs: number;
  expiresAtEpochMs: number;
  usedAtEpochMs: number | null;
  revokedAtEpochMs: number | null;
}

export interface RecoveryTokenRecord {
  tokenHash: string;
  userId: string;
  expiresAtEpochMs: number;
  usedAtEpochMs: number | null;
}

export function toSelfUser(user: StoredUser): SelfUserDto {
  return {
    userId: user.userId,
    username: user.username,
    email: user.email,
    displayName: user.displayName,
    role: user.role,
    badge: user.badge,
    avatarUrl: user.avatarUrl,
    bio: user.bio,
    interests: [...user.interests],
    language: user.language,
    privacy: { ...user.privacy },
    authProvider: user.authProvider,
    createdAtEpochMs: user.createdAtEpochMs,
    updatedAtEpochMs: user.updatedAtEpochMs,
  };
}

export function toPublicUser(user: StoredUser): PublicUserDto {
  return {
    userId: user.userId,
    username: user.username,
    displayName: user.displayName,
    role: user.role,
    badge: user.badge,
    avatarUrl: user.avatarUrl,
    bio: user.bio,
    interests: [...user.interests],
    createdAtEpochMs: user.createdAtEpochMs,
  };
}

export function toAccountRef(user: StoredUser, sessionContextId: string): AccountRefDto {
  return {
    userId: user.userId,
    role: user.role,
    guest: false,
    sessionContextId,
    displayName: user.displayName,
  };
}

export function generateContractUserId(): string {
  return `u_${crypto.randomBytes(8).toString("hex")}`;
}

export function generateSessionFamilyId(): string {
  return `sess_${crypto.randomBytes(8).toString("hex")}`;
}

export interface AuthStore {
  createUser(input: Omit<StoredUser, "userId" | "createdAtEpochMs" | "updatedAtEpochMs" | "deletedAtEpochMs">): Promise<StoredUser>;
  findActiveUserById(userId: string): Promise<StoredUser | null>;
  findActiveUserByEmail(email: string): Promise<StoredUser | null>;
  findActiveUserByUsername(username: string): Promise<StoredUser | null>;
  findActiveUserByGoogleSub(googleSub: string): Promise<StoredUser | null>;
  updateUserProfile(
    userId: string,
    patch: Partial<Pick<StoredUser, "displayName" | "bio" | "avatarUrl" | "interests" | "language" | "privacy" | "passwordHash">>
  ): Promise<StoredUser | null>;
  deleteUser(userId: string): Promise<boolean>;

  saveRefreshToken(record: RefreshTokenRecord): Promise<void>;
  findRefreshToken(tokenHash: string): Promise<RefreshTokenRecord | null>;
  /** Atomic compare-and-set; durable adapters must use a conditional update/transaction. */
  markRefreshTokenUsed(tokenHash: string, usedAtEpochMs: number): Promise<boolean>;
  revokeSessionFamily(sessionFamilyId: string, revokedAtEpochMs: number): Promise<void>;
  isSessionFamilyRevoked(sessionFamilyId: string): Promise<boolean>;
  revokeAllUserSessions(userId: string, revokedAtEpochMs: number): Promise<void>;
  registerFamilyJti(sessionFamilyId: string, jti: string): Promise<void>;
  revokeJti(jti: string): Promise<void>;
  isJtiRevoked(jti: string): Promise<boolean>;

  saveRecoveryToken(record: RecoveryTokenRecord): Promise<void>;
  findRecoveryToken(tokenHash: string): Promise<RecoveryTokenRecord | null>;
  /** Atomic compare-and-set, before applying any password update. */
  markRecoveryTokenUsed(tokenHash: string, usedAtEpochMs: number): Promise<boolean>;
  /** Atomically claim a fresh token, change password, and revoke every existing session. */
  confirmPasswordRecovery(tokenHash: string, passwordHash: string, now: number): Promise<boolean>;
}

export class InMemoryAuthStore implements AuthStore {
  private readonly usersById = new Map<string, StoredUser>();
  private readonly refreshTokens = new Map<string, RefreshTokenRecord>();
  private readonly revokedFamilies = new Set<string>();
  private readonly familyJtis = new Map<string, Set<string>>();
  private readonly revokedJtis = new Set<string>();
  private readonly recoveryTokens = new Map<string, RecoveryTokenRecord>();

  async createUser(
    input: Omit<StoredUser, "userId" | "createdAtEpochMs" | "updatedAtEpochMs" | "deletedAtEpochMs">
  ): Promise<StoredUser> {
    // This check and insertion must be one atomic operation (no await between them).
    const email = input.email.trim().toLowerCase();
    const username = input.username.trim().toLowerCase();
    for (const existing of this.usersById.values()) {
      if (existing.deletedAtEpochMs === null && (existing.email === email
          || existing.username === username
          || (input.googleSub !== null && existing.googleSub === input.googleSub))) {
        throw new AppError(409, "CONFLICT", "Pendaftaran tidak dapat diproses dengan kredensial tersebut");
      }
    }
    const now = Date.now();
    const user: StoredUser = {
      ...input,
      email,
      username,
      interests: [...input.interests],
      privacy: { ...input.privacy },
      userId: generateContractUserId(),
      createdAtEpochMs: now,
      updatedAtEpochMs: now,
      deletedAtEpochMs: null,
    };
    this.usersById.set(user.userId, user);
    return user;
  }

  async findActiveUserById(userId: string): Promise<StoredUser | null> {
    const user = this.usersById.get(userId);
    if (!user || user.deletedAtEpochMs !== null) {
      return null;
    }
    return user;
  }

  async findActiveUserByEmail(email: string): Promise<StoredUser | null> {
    const target = email.trim().toLowerCase();
    for (const user of this.usersById.values()) {
      if (user.deletedAtEpochMs === null && user.email === target) {
        return user;
      }
    }
    return null;
  }

  async findActiveUserByUsername(username: string): Promise<StoredUser | null> {
    const target = username.trim().toLowerCase();
    for (const user of this.usersById.values()) {
      if (user.deletedAtEpochMs === null && user.username === target) {
        return user;
      }
    }
    return null;
  }

  async findActiveUserByGoogleSub(googleSub: string): Promise<StoredUser | null> {
    for (const user of this.usersById.values()) {
      if (user.deletedAtEpochMs === null && user.googleSub === googleSub) {
        return user;
      }
    }
    return null;
  }

  async updateUserProfile(
    userId: string,
    patch: Partial<Pick<StoredUser, "displayName" | "bio" | "avatarUrl" | "interests" | "language" | "privacy" | "passwordHash">>
  ): Promise<StoredUser | null> {
    const user = await this.findActiveUserById(userId);
    if (!user) {
      return null;
    }
    if (patch.displayName !== undefined) user.displayName = patch.displayName;
    if (patch.bio !== undefined) user.bio = patch.bio;
    if (patch.avatarUrl !== undefined) user.avatarUrl = patch.avatarUrl;
    if (patch.interests !== undefined) user.interests = [...patch.interests];
    if (patch.language !== undefined) user.language = patch.language;
    if (patch.privacy !== undefined) user.privacy = { ...patch.privacy };
    if (patch.passwordHash !== undefined) user.passwordHash = patch.passwordHash;
    user.updatedAtEpochMs = Date.now();
    return user;
  }

  async deleteUser(userId: string): Promise<boolean> {
    const user = await this.findActiveUserById(userId);
    if (!user) {
      return false;
    }
    const now = Date.now();
    user.deletedAtEpochMs = now;
    user.updatedAtEpochMs = now;
    user.passwordHash = null;
    user.googleSub = null;
    await this.revokeAllUserSessions(userId, now);
    return true;
  }

  async saveRefreshToken(record: RefreshTokenRecord): Promise<void> {
    this.refreshTokens.set(record.tokenHash, { ...record });
  }

  async findRefreshToken(tokenHash: string): Promise<RefreshTokenRecord | null> {
    return this.refreshTokens.get(tokenHash) ?? null;
  }

  async markRefreshTokenUsed(tokenHash: string, usedAtEpochMs: number): Promise<boolean> {
    const rec = this.refreshTokens.get(tokenHash);
    if (!rec || rec.usedAtEpochMs !== null || rec.revokedAtEpochMs !== null
        || rec.expiresAtEpochMs <= usedAtEpochMs || this.revokedFamilies.has(rec.sessionFamilyId)) {
      return false;
    }
    rec.usedAtEpochMs = usedAtEpochMs;
    return true;
  }

  async revokeSessionFamily(sessionFamilyId: string, revokedAtEpochMs: number): Promise<void> {
    this.revokedFamilies.add(sessionFamilyId);
    for (const rec of this.refreshTokens.values()) {
      if (rec.sessionFamilyId === sessionFamilyId && rec.revokedAtEpochMs === null) {
        rec.revokedAtEpochMs = revokedAtEpochMs;
      }
    }
    const jtis = this.familyJtis.get(sessionFamilyId);
    if (jtis) {
      for (const jti of jtis) {
        this.revokedJtis.add(jti);
      }
    }
  }

  async isSessionFamilyRevoked(sessionFamilyId: string): Promise<boolean> {
    return this.revokedFamilies.has(sessionFamilyId);
  }

  async revokeAllUserSessions(userId: string, revokedAtEpochMs: number): Promise<void> {
    const families = new Set<string>();
    for (const rec of this.refreshTokens.values()) {
      if (rec.userId === userId) {
        families.add(rec.sessionFamilyId);
      }
    }
    for (const fam of families) {
      await this.revokeSessionFamily(fam, revokedAtEpochMs);
    }
  }

  async registerFamilyJti(sessionFamilyId: string, jti: string): Promise<void> {
    let set = this.familyJtis.get(sessionFamilyId);
    if (!set) {
      set = new Set<string>();
      this.familyJtis.set(sessionFamilyId, set);
    }
    set.add(jti);
  }

  async revokeJti(jti: string): Promise<void> {
    this.revokedJtis.add(jti);
  }

  async isJtiRevoked(jti: string): Promise<boolean> {
    return this.revokedJtis.has(jti);
  }

  async saveRecoveryToken(record: RecoveryTokenRecord): Promise<void> {
    this.recoveryTokens.set(record.tokenHash, { ...record });
  }

  async findRecoveryToken(tokenHash: string): Promise<RecoveryTokenRecord | null> {
    return this.recoveryTokens.get(tokenHash) ?? null;
  }

  async markRecoveryTokenUsed(tokenHash: string, usedAtEpochMs: number): Promise<boolean> {
    const rec = this.recoveryTokens.get(tokenHash);
    if (!rec || rec.usedAtEpochMs !== null || rec.expiresAtEpochMs <= usedAtEpochMs) {
      return false;
    }
    rec.usedAtEpochMs = usedAtEpochMs;
    return true;
  }
  async confirmPasswordRecovery(tokenHash: string, passwordHash: string, now: number): Promise<boolean> {
    const token=this.recoveryTokens.get(tokenHash);
    if(!token||token.usedAtEpochMs!==null||token.expiresAtEpochMs<=now)return false;
    const user=this.usersById.get(token.userId);
    if(!user||user.deletedAtEpochMs!==null)return false;
    // No await: one operation, matching the durable adapter's transaction semantics.
    token.usedAtEpochMs=now;user.passwordHash=passwordHash;user.updatedAtEpochMs=now;
    for(const r of this.refreshTokens.values())if(r.userId===user.userId){
      r.revokedAtEpochMs=r.revokedAtEpochMs??now;this.revokedFamilies.add(r.sessionFamilyId);
      for(const jti of this.familyJtis.get(r.sessionFamilyId)??[])this.revokedJtis.add(jti);
    }
    return true;
  }
}

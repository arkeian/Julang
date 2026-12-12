import crypto from "node:crypto";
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

export type SelfUserDto = Omit<StoredUser, "googleSub" | "passwordHash" | "deletedAtEpochMs">;
export type PublicUserDto = Pick<
  StoredUser,
  "userId" | "username" | "displayName" | "role" | "badge" | "avatarUrl" | "bio" | "interests" | "createdAtEpochMs"
>;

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
  const { googleSub: _g, passwordHash: _p, deletedAtEpochMs: _d, ...rest } = user;
  return { ...rest, interests: [...user.interests], privacy: { ...user.privacy } };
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
  return { userId: user.userId, role: user.role, guest: false, sessionContextId, displayName: user.displayName };
}

export const generateContractUserId = (): string => `u_${crypto.randomBytes(8).toString("hex")}`;
export const generateSessionFamilyId = (): string => `sess_${crypto.randomBytes(8).toString("hex")}`;

export interface AuthStore {
  readonly durable?: boolean;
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

  /** Atomically recheck credentials and persist the bound family, JTI and refresh token. */
  saveSession(record: RefreshTokenRecord, jti: string, expectedPasswordHash: string | null): Promise<void>;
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

import { AppError } from "../core/errors";

export interface VerifiedGoogleIdentity {
  sub: string;
  email: string;
  name: string;
  picture: string | null;
}

export interface GoogleIdTokenVerifier {
  verify(idToken: string, expectedNonce?: string): Promise<VerifiedGoogleIdentity>;
}

export class UnconfiguredGoogleVerifier implements GoogleIdTokenVerifier {
  async verify(): Promise<VerifiedGoogleIdentity> {
    throw new AppError(
      503,
      "UNAVAILABLE",
      "Masuk Google belum dikonfigurasi pada server ini. Gunakan akun lokal atau hubungi pengelola.",
      { retryable: false }
    );
  }
}

export interface GoogleTokenRawClaims {
  iss?: unknown;
  aud?: unknown;
  sub?: unknown;
  email?: unknown;
  email_verified?: unknown;
  name?: unknown;
  picture?: unknown;
  exp?: unknown;
  nonce?: unknown;
}

export type GoogleSignatureVerifierFn = (idToken: string) => Promise<GoogleTokenRawClaims>;

const VALID_GOOGLE_ISSUERS = new Set([
  "https://accounts.google.com",
  "accounts.google.com",
]);

/**
 * Validates verified Google ID token claims strictly against issuer, audience,
 * expiry, verified email, and optional nonce. Never accepts unsigned or fake tokens.
 */
export class ClaimValidatingGoogleVerifier implements GoogleIdTokenVerifier {
  private readonly expectedClientId: string;
  private readonly signatureVerifier: GoogleSignatureVerifierFn;
  private readonly nowSec: () => number;

  constructor(
    expectedClientId: string,
    signatureVerifier: GoogleSignatureVerifierFn,
    nowSec: () => number = () => Math.floor(Date.now() / 1000)
  ) {
    if (!expectedClientId || !expectedClientId.trim()) {
      throw new Error("expectedClientId must be non-empty");
    }
    this.expectedClientId = expectedClientId.trim();
    this.signatureVerifier = signatureVerifier;
    this.nowSec = nowSec;
  }

  async verify(idToken: string, expectedNonce?: string): Promise<VerifiedGoogleIdentity> {
    let claims: GoogleTokenRawClaims;
    try {
      claims = await this.signatureVerifier(idToken);
    } catch (err) {
      if (err instanceof AppError) {
        throw err;
      }
      throw new AppError(401, "UNAUTHORIZED", "Token identitas Google tidak valid");
    }

    if (typeof claims.iss !== "string" || !VALID_GOOGLE_ISSUERS.has(claims.iss)) {
      throw new AppError(401, "UNAUTHORIZED", "Penerbit token Google tidak valid");
    }
    if (claims.aud !== this.expectedClientId) {
      throw new AppError(401, "UNAUTHORIZED", "Audiens token Google tidak cocok");
    }
    if (typeof claims.exp !== "number" || claims.exp <= this.nowSec()) {
      throw new AppError(401, "UNAUTHORIZED", "Token identitas Google telah kedaluwarsa");
    }
    if (claims.email_verified !== true) {
      throw new AppError(403, "FORBIDDEN", "Email akun Google belum terverifikasi");
    }
    if (typeof claims.sub !== "string" || !claims.sub.trim()) {
      throw new AppError(401, "UNAUTHORIZED", "Subjek akun Google tidak valid");
    }
    if (typeof claims.email !== "string" || !claims.email.includes("@")) {
      throw new AppError(401, "UNAUTHORIZED", "Email akun Google tidak tersedia");
    }
    if (expectedNonce !== undefined && claims.nonce !== expectedNonce) {
      throw new AppError(401, "UNAUTHORIZED", "Nonce token Google tidak cocok");
    }

    const displayName =
      typeof claims.name === "string" && claims.name.trim().length > 0
        ? claims.name.trim().slice(0, 64)
        : claims.email.split("@")[0];
    const picture =
      typeof claims.picture === "string" && claims.picture.startsWith("https://")
        ? claims.picture
        : null;

    return {
      sub: claims.sub.trim(),
      email: claims.email.trim().toLowerCase(),
      name: displayName,
      picture,
    };
  }
}

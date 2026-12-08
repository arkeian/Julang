# Google OAuth & Credential Manager Setup Guide (Owner-Only Action — `DEC-05`)

> **Security Rule (`[U005]`, `[REL017]`, `[M010]`)**: OAuth Client IDs, signing keystores, and Google Cloud Console registration must be configured by the project owner. Never commit signing keys, `google-services.json`, or client secrets to Git, and never paste secrets into chat logs.

## 1. Prerequisites
1. Finalize the permanent Android `applicationId` (`DEC-02`; currently `com.example.julang` for development).
2. Apply W03's Gradle dependency additions in `docs/julang/packages/W03/INTEGRATION_REQUEST.md` (`androidx.credentials:credentials`, `androidx.credentials:credentials-play-services-auth`, `com.google.android.libraries.identity.googleid:googleid`).

## 2. Google Cloud Console Setup
1. Open Google Cloud Console -> **APIs & Services -> OAuth consent screen**:
   - Select **External** (or Internal if testing strictly in a Google Workspace org).
   - App name: `Julang`, user support email, developer contact email.
   - Scopes: `openid`, `email`, `profile` only (data minimization `[SEC005]`).
   - Add test users while the consent screen is in **Testing** status; submit for verification before public Google Play rollout.
2. Create **Web application** OAuth 2.0 Client ID (used as `serverClientId` / backend `GOOGLE_CLIENT_ID` audience verification):
   - No client secret needs to be embedded in the Android APK (`[SEC009]`).
   - Record the Web Client ID (`<id>.apps.googleusercontent.com`) for backend `GOOGLE_CLIENT_ID` and Android debug/release build config.
3. Create **Android** OAuth 2.0 Client IDs (one for debug keystore, one for Play App Signing release SHA-1):
   - Package name: `<final applicationId>` (`com.example.julang` during dev).
   - Obtain SHA-1 certificate fingerprints locally (never commit keystore passwords):
     ```bash
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
     ```
   - For Google Play release, copy the **App signing key certificate SHA-1** from Play Console -> *Setup -> App signing*.

## 3. Backend Wiring (`GOOGLE_CLIENT_ID`)
1. Set `GOOGLE_CLIENT_ID=<web-client-id>.apps.googleusercontent.com` in `~/.config/julang/backend.env` (never in `.env.example` or Git).
2. Wire a JWKS/RS256 verifier (e.g., `google-auth-library` or `jose` verifying `https://www.googleapis.com/oauth2/v3/certs`) into `ClaimValidatingGoogleVerifier` inside `backend/src/server.ts`.
3. Until `GOOGLE_CLIENT_ID` is configured, `UnconfiguredGoogleVerifier` fails closed with HTTP `503 UNAVAILABLE` and `UnconfiguredGoogleSignInClient` informs the user cleanly.

## 4. Google Play Data Safety & Account Deletion Compliance (`[U012]`, `[U021]`, `[REL003]`)
- Declare collected account fields (`email`, `displayName`, optional `bio`/`avatarUrl`) and security practices (TLS in transit, Android Keystore AES-256-GCM at rest, account deletion endpoint `DELETE /api/v1/users/me` + in-app `AccountProfileFragment` deletion flow).
- Ensure a public web deletion-request page or endpoint is documented before Play submission if users may request deletion outside the app.

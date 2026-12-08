# Shared change request — W03 Integration into Gradle, Manifest, Backups & App Shell

- **Package and requirement IDs**: W03 (`[U001]`, `[U002]`, `[U008]`, `[U009]`, `[U010]`, `[U014]`, `[U015]`, `[SEC007]`, `[SEC008]`, `[SEC010]`)
- **Exact shared paths and proposed patch**:
  1. `gradle/libs.versions.toml` & `app/build.gradle.kts` (needed when wiring real Credential Manager Google Sign-In UI after `DEC-05`):
     Add AndroidX Credential Manager + Google ID library entries (`androidx.credentials:credentials:1.5.0`, `androidx.credentials:credentials-play-services-auth:1.5.0`, `com.google.android.libraries.identity.googleid:googleid:1.1.1` — verify latest stable versions at integration time). Existing W03 Java files compile with zero new dependencies today via the `GoogleSignInBridge.GoogleSignInClient` seam.
  2. `app/src/main/res/xml/backup_rules.xml` & `app/src/main/res/xml/data_extraction_rules.xml`:
     Add exclusions for W03 encrypted token and account metadata stores (`[U009]`, `[SEC010]`):
     ```xml
     <exclude domain="sharedpref" path="rw_auth_secure_tokens.xml" />
     <exclude domain="sharedpref" path="rw_auth_accounts.xml" />
     ```
  3. `app/src/main/AndroidManifest.xml` & `app/src/main/res/xml/network_security_config.xml` (coordinator/W09):
     Ensure `android:usesCleartextTraffic="false"` in main/release manifest and allow cleartext `http://10.0.2.2` / `127.0.0.1` / `localhost` **only** in a `src/debug/res/xml/network_security_config.xml` (`[SEC007]`, `[SEC008]`).
  4. `app/src/main/java/com/example/julang/JulangApplication.java` & `MainActivity.java`:
     - Instantiate singleton `AuthSessionManager` backed by `HttpAuthApiClient(BackendEndpointConfig)` + `AndroidSecureTokenStore(this, !BuildConfig.DEBUG)` + `GoogleSignInBridge(..., !BuildConfig.DEBUG)` and attach `JulangPreferencesStore`.
     - Register `new AccountSettingsAdapter(authSessionManager)` on `SettingsAdapterRegistry` under `AdapterSlot.ACCOUNT_SESSION`.
     - Wire `OnboardingWelcomeFragment`, `AccountSignInFragment`, and `AccountProfileFragment` routes (`julang://settings/account`) from `SettingsFragment` (`account_session` item) and initial launch onboarding check.
- **Why existing contract/seam cannot support it**: `app/build.gradle.kts`, `gradle/libs.versions.toml`, `AndroidManifest.xml`, `backup_rules.xml`, `data_extraction_rules.xml`, `MainActivity.java`, and `JulangApplication.java` are shared files outside W03's owned paths in `contracts/packages.json`.
- **Compatibility / consumers affected**: Preserves W00/W01 shell & Settings until coordinator/W09 integrates W03 screens and `AccountSettingsAdapter`. W05 (`places/reviews`) and W06 (`community`) can immediately consume `AccountRef`, `AuthSessionManager`, and `JulangAuthApiClient` / `ApiEnvelopeParser`.
- **Security, accessibility, build and performance effects**: Excludes encrypted auth prefs from cloud/device backups, prevents release cleartext traffic, and isolates Credential Manager dependency addition to coordinator/W09.
- **Test / migration / rollback**: `rw_auth_secure_tokens.xml` and `rw_auth_accounts.xml` are isolated from legacy `julang_prefs.xml`. Rollback unregisters `AccountSettingsAdapter` and reverts the manifest/Gradle additions cleanly.
- **Coordinator decision and resulting commit**: Pending serialized W03 Gradle verification & W09 shell integration.
- **Affected reviews to invalidate**: None until applied on integration branch.

# Mentor Approval Queue (Consequential Decisions Only)

Routine architecture, contract, icon, and implementation choices are handled autonomously per `[M008]`–`[M010]`. Only consequential product, legal, credential, or missing-input decisions are queued here:

| ID | Consequential Decision | Options & Recommendation | Cost / Risk | Status |
|---|---|---|---|---|
| DEC-01 | Provide missing `julang-color-v27.svg` (SHA-256 `e17e2f...`) and original archives (`Julang-main.zip`, `its-now-main.zip`) outside repo (`JULANG_INPUTS`) | **Recommend**: Place original files in `$HOME/julang-inputs` and export `JULANG_INPUTS`. Required before W02 starts (`[B022]`, `[C001]`). | Blocks W02 mascot rig fidelity; no monetary cost. | **NEEDS OWNER INPUT** |
| DEC-02 | Permanent public Google Play `applicationId` (`[B024]`) | Keep `com.example.julang` during W00–W08 development; choose final reverse-domain ID (e.g. `id.julang.app`) before W03 OAuth SHA-1 registration and W09 signing. | Changing later breaks OAuth/Firebase/Play Console registration. | **NEEDS OWNER DECISION** |
| DEC-03 | Guest browsing vs mandatory sign-in policy (`[U004]`) | **Recommend**: Allow guest browsing of Peta, Jelajah, Cuaca, and public Diskusi reads; require verified account for posting, voting, reviews, photo uploads, and remote AI sync. | Balances pilot onboarding friction against UGC spam/abuse (`[U017]`). | **NEEDS OWNER CONFIRMATION** |
| DEC-04 | Original code/photo redistribution & Play release rights (`[B023]`, `[REL004]`) | Confirm student team ownership of baseline Julang & ITS Now code and verify per-file Wikimedia Commons licenses for all 16 destination photos before Play distribution. | Copyright / takedown / Play policy risk if unverified. | **NEEDS OWNER CONFIRMATION** |
| DEC-05 | Google OAuth Web/Android client setup & Play signing keys (`[U005]`, `[REL017]`) | Owner creates Google Cloud OAuth consent screen + Android/Web client IDs when ready for real Google Sign-In verification in W03/W09. W00–W03 proceed with interface + local dev tests without faking release auth. | External account setup required by owner; free tier available. | **DEFERRED TO W03/W09 OWNER ACTION** |

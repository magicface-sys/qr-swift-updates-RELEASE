# QR Swift — Firebase & Release Security Audit Report

**App:** QR Swift (`com.aistudio.qrswift.kxvpqm`)  
**Platform:** Native Android (Kotlin + Jetpack Compose, Clean Architecture + MVVM)  
**Official Firebase Project:** `gen-lang-client-0163749146` (Database: `ai-studio-android-qrswift-3672524c-41ed-4122-aa12-83d4dca48cba`)

---

## 1. Public Client Identifiers vs. Genuine Secrets

| File / Artifact | Classification | Risk Level | Audit Verdict & Action |
| :--- | :--- | :--- | :--- |
| `firebase-applet-config.json` *(root)* | **Unused Legacy Web Config** (contains web `apiKey` & OAuth Client ID for legacy project `project-63197da1-d14f-4d74-858`) | **Medium** | **Removed from repo & added to `.gitignore`.** Not used by Android (`google-services.json` handles Android). Rotate/delete its web API key in GCP console for `project-63197da1-d14f-4d74-858`. |
| `app/google-services.json` | **Public Firebase Android Client Config** (`gen-lang-client-0163749146`) | **Low** *(hardening required)* | **Preserved intact.** Contains NO OAuth `client_secret`, NO service-account private keys, and NO Gemini Developer API keys. Must be restricted by Android package + SHA-1 + API allowlist in Google Cloud Console. |
| `app/src/main/res/values/firebase_applet_config.xml` | **Public Client Config** (`firestore_database_id` + public `recaptcha_site_key`) | **Low / Safe** | **Preserved intact.** Site key is public; verification secret stays server-side. |
| `.env` / `.env.example` / `BuildConfig` | **Clean** | **None** | Zero `GEMINI_API_KEY`, OAuth secrets, or private keys present. Gemini uses Firebase AI Logic (`Firebase.ai`) + App Check. |
| `debug.keystore.base64` | **Public Android Debug Key Artifact** (AI Studio container builds) | **Low / Platform** | **Preserved untouched** per platform rules. Never used for Google Play production signing; release upload key (`qr-swift-release`) is injected solely via GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`). |
| Hosting Provider Tokens (`WebsiteCredentialVault`) | **User-Supplied Secrets (Device-Local)** | **Low / Protected** | Encrypted via Android Keystore `AES/GCM/NoPadding`, excluded from Firestore and `backup_rules.xml` / `data_extraction_rules.xml`, and redacted from HTTP error logs. |

---

## 2. Code & Configuration Remediations Applied

1. **Removed Stale Root Firebase Config:** Deleted `/firebase-applet-config.json` (which referenced the conflicting legacy project `project-63197da1-d14f-4d74-858`) and excluded it in `/.gitignore`.
2. **Upgraded Firebase App Check to Play Integrity:** Added `com.google.firebase:firebase-appcheck-playintegrity` in `gradle/libs.versions.toml` and `app/build.gradle.kts`; updated `AppCheckHelper.kt` so production release builds (`!BuildConfig.DEBUG`) install `PlayIntegrityAppCheckProviderFactory.getInstance()` while debug builds keep synchronous `.commit()` of `FIREBASE_APPCHECK_DEBUG_TOKEN`.
3. **Hardened Production Error Logging:** Updated `FirestoreErrorHandler.kt` to mask user emails/UIDs, redact `/users/<uid>` paths, and strip credential/Bearer patterns before writing to `Log.e` in release builds.
4. **Hardened Security Rules Across Services:**
   - `firestore.rules`: Enforced strict `https://` scheme validation on non-empty `photoUrl` and `publishedUrl` fields (on top of global default-deny, owner isolation, strict key allowlists, server timestamp bounds, and immutable ownership fields).
   - `storage.rules` & `database.rules.json`: Added explicit default-deny (`false`) policies for Firebase Storage and Realtime Database (unused by QR Swift).
   - `WebsiteEditorSubPanels.kt`: Validated `https://` scheme before opening `publishedUrl` via `Intent.ACTION_VIEW`.
5. **Hardened `.gitignore` & Backup Rules:** Added exclusions for `*.jks`, `*.keystore`, `*.p12`, `*.pfx`, `*.pem`, `*service-account*.json`, `*firebase-adminsdk*.json`, `.env.*`, and release binaries; populated `backup_rules.xml` and `data_extraction_rules.xml` to exclude encrypted credential storage and local databases.
6. **Fixed & Hardened `.github/workflows/main.yml`:** Fixed the broken line-28 keystore decode command, added `permissions: contents: read`, added secret-hygiene checks and `./gradlew :app:testDebugUnitTest` gating before release builds, and added `if: always()` cleanup for temporary `$RUNNER_TEMP/qr-swift-release-new.jks`.

---

## 3. Exact External Console & Git History Actions Required

Because Google Cloud Console IAM, Play Integrity linking, and remote Git history rewrites are external to the Android workspace, perform these steps once:

### A. Restrict the Android Firebase API Key (`gen-lang-client-0163749146`)
1. Open **Google Cloud Console → APIs & Services → Credentials** for project `gen-lang-client-0163749146`.
2. Select the Android API key matching `app/google-services.json`.
3. Under **Application restrictions**, choose **Android apps** and add:
   - Package: `com.aistudio.qrswift.kxvpqm` + Debug SHA-1 (`4F:E0:D6:99:69:20:7A:6D:07:BE:8C:D1:85:AF:4B:2F:D3:0D:48:13`)
   - Package: `com.aistudio.qrswift.kxvpqm` + **Release Upload Key SHA-1** *(and Google Play App Signing SHA-1 from Play Console → Setup → App Signing)*.
4. Under **API restrictions**, select **Restrict key** and allowlist **only**:
   - Firebase Installations API
   - Firebase App Check API
   - Firebase AI Logic / Vertex AI in Firebase API
   - Cloud Firestore API
   - Identity Toolkit API
   - Token Service API
   *(Do not leave unrestricted or broad APIs like Maps or unauthenticated Generative Language APIs enabled unless explicitly required.)*

### B. Register Release SHA-1 & Play Integrity (`gen-lang-client-0163749146`)
1. In **Firebase Console → Project Settings → Your Apps (`com.aistudio.qrswift.kxvpqm`)**, add your **Release Upload SHA-1 & SHA-256** (and **Google Play App Signing SHA-1 & SHA-256**) so Google Sign-In works in release/Play Store builds.
2. Download the refreshed `app/google-services.json` if Firebase adds additional SHA-1 Android OAuth client entries (keep `project_id: gen-lang-client-0163749146` and existing Web OAuth client `type: 3`).
3. In **Firebase Console → App Check → Apps → QR Swift**, click **Play Integrity** and link your Google Cloud project / Play Console app integrity configuration.
4. In **Firebase Console → Authentication → Sign-in method**, ensure **Google** is enabled and **Anonymous** remains disabled.

### C. Rotate / Delete the Unused Legacy Web Key (`project-63197da1-d14f-4d74-858`)
1. Open **Google Cloud Console → APIs & Services → Credentials** for project `project-63197da1-d14f-4d74-858`.
2. Delete or restrict/disable the legacy web browser API key previously referenced in the removed root `firebase-applet-config.json`.

### D. Purge `firebase-applet-config.json` from Git History (If Previously Pushed)
In a local clone of `magicface-sys/qr-swift-updates-RELEASE` (after backing up the repo):
```bash
git filter-repo --path firebase-applet-config.json --invert-paths
git push --force-with-lease origin main
```
Ensure GitHub Repository **Settings → Secrets and variables → Actions** defines:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_PASSWORD`

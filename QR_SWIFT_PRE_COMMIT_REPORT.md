# QR Swift — Pre-Commit Review & GitHub CI Readiness Report

- **Repository:** `magicface-sys/qr-swift-updates-RELEASE`
- **Current Branch / Base Commit:** `main` (`0734920`)
- **Review Date:** 2026-12-22
- **Git Write Status:** **NO files staged, NO commits created, NO pushes performed, NO secrets modified.**

---

## 1. Final Git & Hygiene Review

### Summary of Working Tree
- **Modified tracked files:** 41 (`+812 / -226` lines)
- **New untracked test file:** `app/src/test/java/com/example/LocalLlmLifecycleTest.kt`
- **New untracked documentation reports:** `QR_SWIFT_AUDIT_REPORT.md`, `QR_SWIFT_PRE_COMMIT_REPORT.md`
- **File deletions / renames / mode changes:** **0** (`git diff --summary` returned empty)
- **Whitespace / conflict marker check:** **PASS** (`git diff --check` exited `0`)
- **Staged files:** **0** (`git diff --cached --name-only` empty)
- **Temporary / credential files present:** **0** (`app/google-services.json`, `debug.keystore`, `my-upload-key.jks`, and `firestore-debug.log` are all confirmed absent)
- **Secret literal scan:** **0 matches** (`AIza...`, `-----BEGIN ... PRIVATE KEY-----`, `client_secret`, `ghp_...`, `sk-...`, `AKIA...`) across all 41 modified files plus `LocalLlmLifecycleTest.kt`

### Configuration Invariance Verification
| Configuration | Expected / Preserved | Changed? |
|---------------|----------------------|----------|
| `applicationId` | `com.aistudio.qrswift.kxvpqm` | **No** (unchanged) |
| Package structure / namespace | `com.example` | **No** (unchanged) |
| `versionCode` / `versionName` | `11` / `"2.5.0"` | **No** (unchanged) |
| `minSdk` / `targetSdk` / Java | `24` / `36` / Java 11 | **No** (unchanged) |
| `signingConfigs` (`release` & `debugConfig`) | Untouched (1-space indentation fix on `keyAlias` only) | **No** (values unchanged) |
| `firebase_applet_config.xml` | `firestore_database_id` & `recaptcha_site_key` untouched | **No** (unchanged) |
| `AndroidManifest.xml` | Removed redundant `android:label="@string/app_name"` from `.MainActivity` only | Minimal lint fix |

### Complete List of Files Changed (41 Modified + 1 New Test)

**Group 1 — Access Control, App Lifecycle & Backup/Config Hygiene (7 files)**
- `app/src/main/java/com/example/MainActivity.kt` *(allow `GENERATE_CONTAINER` in Guest Mode)*
- `app/src/main/java/com/example/QrSwiftApplication.kt` *(restore `UpdateScheduler.sync` + `qrDataTransferManager.cleanupStaleTempFiles()`)*
- `app/src/main/res/xml/backup_rules.xml` *(exclude `qr_swift_local.db*`)*
- `app/src/main/res/xml/data_extraction_rules.xml` *(exclude `qr_swift_local.db*` for cloud backup & device transfer)*
- `app/src/main/AndroidManifest.xml` *(remove redundant `android:label` on `.MainActivity`)*
- `app/build.gradle.kts` *(fix 1-space indentation on `keyAlias`)*
- `app/src/test/java/com/example/AuthAccessControlAndTransferTest.kt` *(guest Generate Container regression test)*

**Group 2 — Import/Export Streams, Pagination & Cancellation Safety (9 files)**
- `app/src/main/java/com/example/data/local/HistoryDao.kt` *(deterministic `getPage(limit, offset)` & `getAllContents()`)*
- `app/src/main/java/com/example/data/local/HistoryRepository.kt` *(paginated `getAllForExport()` & `getAllContents()`)*
- `app/src/main/java/com/example/domain/qr/QrDataTransferManager.kt` *(`.use {}` stream close, `CancellationException` rethrow, temp-file cleanup)*
- `app/src/main/java/com/example/domain/qr/QrExportManager.kt` *(cancellation-safe `try/catch`, partial file cleanup)*
- `app/src/main/java/com/example/domain/container/ContainerExporter.kt` *(cancellation-safe `try/catch`, partial file cleanup)*
- `app/src/main/java/com/example/ui/transfer/ImportExportViewModel.kt` *(`totalHistoryCount`, full export & duplicate queries, stream close on all paths)*
- `app/src/main/java/com/example/ui/transfer/ImportExportScreen.kt` *(remove duplicate close, show `totalHistoryCount`)*
- `app/src/main/java/com/example/ui/transfer/GoogleSheetsTransferSection.kt` *(show `totalHistoryCount`)*
- `app/src/test/java/com/example/QrSwiftRobolectricIntegrationTest.kt` *(625-row paginated export & duplicate-set regression test)*

**Group 3 — On-Device LLM Concurrency, ML Kit & CameraX Safety (11 files)**
- `app/src/main/java/com/example/domain/assistant/LocalLlm.kt` *(reference-counted non-blocking `ManagedEngine`, `mutex` serialization, `CancellationException` rethrow, `.tmp` cleanup)*
- `app/src/main/java/com/example/domain/assistant/AssistantEngine.kt` *(route local LLM output through `AiSafetyGuard.sanitizeAssistantOutput()`)*
- `app/src/main/java/com/example/ui/assistant/AssistantViewModel.kt` *(rethrow `CancellationException` in `send()`)*
- `app/src/main/java/com/example/domain/assistant/PhotoLabeler.kt` *(`.addOnCanceledListener` + cancellation rethrow)*
- `app/src/main/java/com/example/domain/container/ContainerTextRecognizer.kt` *(`.addOnCanceledListener` + cancellation rethrow)*
- `app/src/main/java/com/example/domain/product/MlKitProductAnalyzer.kt` *(cancellation-safe `try/catch`)*
- `app/src/main/java/com/example/data/appearance/BackgroundImageStore.kt` *(`finally` bitmap recycle, `compress()` check, `.tmp` cleanup)*
- `app/src/main/java/com/example/ui/scanner/ScannerScreen.kt` *(`disposed` / `isShutdown` guards, `buffer.remaining()` check)*
- `app/src/main/java/com/example/ui/product/ScanToSelectCameraOverlay.kt` *(`disposed` guard, `ImageProxy.close()` in `finally`)*
- `app/src/test/java/com/example/AssistantLogicTest.kt` *(2 `AiSafetyGuard` tests)*
- `app/src/test/java/com/example/LocalLlmLifecycleTest.kt` *(**new**: 3 `ManagedEngine` lifecycle/race tests)*

**Group 4 — Firebase Rules, Auth, Cloud Validation & Cloudflare Worker Security (6 files)**
- `firestore.rules` *(split `match /devices/{deviceId}` `get` vs `list`)*
- `firestore.test.js` *(explicit owner `devices` `get`/`list` & cross-user `get`/`list`/`delete` assertions)*
- `app/src/main/java/com/example/data/auth/AuthRepository.kt` *(subcollection cleanup on `deleteAccount()`, `NoCredentialException` handling, dynamic `default_web_client_id` + justified `@SuppressLint("DiscouragedApi")`)*
- `app/src/main/java/com/example/data/firebase/AppCheckHelper.kt` *(justified `@SuppressLint("ApplySharedPref")` / `@Suppress("UseKtx")` + commit return check)*
- `app/src/main/java/com/example/data/website/WebsiteCloudRepository.kt` *(UTF-8 byte-size check, `https://`-only `publishedUrl`)*
- `cloudflare-worker/website-studio-worker.js` *(405/415/413/400/401/429/502/503, prototype-pollution protection, bounded storage, hashed-IP rate limit, security headers)*

**Group 5 — UI Compatibility, Lint Polish & CI Secret Cleanup (9 files)**
- `app/src/main/java/com/example/ui/notifications/NotificationSettingsSheet.kt` *(API 26 guard for notification settings intent)*
- `app/src/main/java/com/example/ui/notifications/NotificationSettingsScreen.kt` *(`Icons.AutoMirrored.Outlined.VolumeUp`)*
- `app/src/main/java/com/example/ui/product/ProductDetailSheet.kt` *(`Icons.AutoMirrored.Outlined.OpenInNew`)*
- `app/src/main/java/com/example/ui/product/ProductFinderScreen.kt` *(`Icons.AutoMirrored.Outlined.OpenInNew`)*
- `app/src/main/java/com/example/data/product/ProductFinderRepository.kt` *(User-Agent uses `BuildConfig.VERSION_NAME`)*
- `app/src/main/res/values/strings.xml` *(fix `"Built-in in-app"` typo)*
- `.gitignore` *(add `app/google-services.json`)*
- `.github/workflows/release.yml` *(add `if: always()` cleanup of temporary keystore & `app/google-services.json`)*
- `.github/workflows/tests.yml` *(add `if: always()` cleanup of `app/google-services.json`)*

---

## 2. Test Integrity Verification

- **No source/test files modified since the latest passing Gradle/emulator runs** (newest source mtime `07:44 UTC`, latest JUnit XML report mtime `07:51 UTC`).
- **No disabled, skipped, or weakened tests:** `rg "@Ignore|@Disabled|assumeTrue|assumeFalse" app/src/test/` returned **0 matches**.
- **`FirebaseSecurityRegressionTest.kt` integrity:** Completely unmodified — still enforces official `project_id` (`gen-lang-client-0163749146`), absence of `firebase-applet-config.json` and `client_secret`, package `com.aistudio.qrswift.kxvpqm`, OAuth client types `1` and `3`, official `firestore_database_id`, App Check debug/Play Integrity modes, PII masking, and Auth cancellation/error handling.

### Latest Verified Results
| Suite / Check | Result | Notes |
|---------------|--------|-------|
| `:app:testDebugUnitTest` (23 suites) | **132 passed, 1 failed (`BLOCKED`), 0 errors, 0 skipped** (133 total) | Sole failure is `FirebaseSecurityRegressionTest:49` against dummy CI JSON (`unit-test-project` vs `gen-lang-client-0163749146`). All 132 other tests pass. |
| `firestore.test.js` (Firestore Emulator `v1.19.8`) | **5 / 5 PASS** | Guest denial, owner CRUD, split `devices` `get`/`list` & cross-user denial, append-only events, KDF floor, shadow/future-timestamp rejection, website schema/HTTPS limits. |
| Cloudflare Worker Smoke Tests (Node ESM) | **15 / 15 PASS** | Method/Content-Type/size/slug checks, `__proto__` sanitization, `STATS_API_KEY`, proxy guards, `429` rate limit, KV `503`. |
| `:app:lintDebug` | **0 errors, 85 warnings** | Reduced from 94 → 89 → 85; genuine fixes applied & intentional warnings suppressed with justification. |
| `:app:assembleDebug` | **PASS (`181M` debug APK)** | Verified with ephemeral `debug.keystore` (deleted immediately on exit). |

---

## 3. CI Configuration Review (`.github/workflows/tests.yml` & `main.yml`)

### `.github/workflows/tests.yml` (`Unit Tests`)
- **Secret access:** `GOOGLE_SERVICES_JSON_BASE64` is passed via step `env:` (line 22) and exists in GitHub Actions secrets (`gh secret list` confirmed). **Never logged or printed.**
- **Decoding:** Line 27 runs `echo "$GOOGLE_SERVICES_JSON_BASE64" | tr -d '\r\n' | base64 --decode > app/google-services.json`, followed by `test -s app/google-services.json`. *(Minor optional polish: `printf '%s'` instead of `echo`, matching `main.yml:51`.)*
- **Failure cleanup:** Line 59–61 `Cleanup temporary Firebase config` runs with **`if: always()`** and executes `rm -f app/google-services.json`, ensuring cleanup even on test failure.
- **Reports & diagnostics:** Line 52–57 `Upload test reports` runs with **`if: always()`** and uploads `app/build/reports/tests/` (HTML report + failure stacktraces).
- **Important trigger note:**
  - `tests.yml` triggers on **`pull_request`** and **`workflow_dispatch`** (NOT `push`).
  - For **same-repository PRs** (from a branch in `magicface-sys/qr-swift-updates-RELEASE`), GitHub injects `GOOGLE_SERVICES_JSON_BASE64`, so `FirebaseSecurityRegressionTest` validates the **real** Firebase configuration.
  - For **fork PRs**, GitHub withholds secrets and `tests.yml` falls back to dummy `unit-test-project` JSON (expected; `FirebaseSecurityRegressionTest` will fail there).
- **Critical workflow distinction (`main.yml`):**
  - Pushing directly to **`main`** triggers [`.github/workflows/main.yml`](file:///home/antigravity/magicface-sys/qr-swift-updates-RELEASE/.github/workflows/main.yml), which runs `:app:testDebugUnitTest` **and** automatically builds a signed release APK & AAB (`assembleRelease bundleRelease`).
  - **Recommendation:** Push to a **feature branch** and open a **Pull Request** so `tests.yml` validates **133/133** unit tests with the real `GOOGLE_SERVICES_JSON_BASE64` secret **before** merging to `main` and triggering a release build.
- **Optional future CI enhancements (not changed now):**
  - Add `app/build/test-results/testDebugUnitTest/` to the uploaded artifact path alongside HTML reports.
  - Add a job running `firestore.test.js` on the Firestore Emulator and Worker Node smoke checks.

---

## 4. Recommended Commit Plan (5 Logical Commits)

1. **`fix(access,lifecycle): allow guest container generation and restore update sync`**
   - `MainActivity.kt`, `QrSwiftApplication.kt`, `backup_rules.xml`, `data_extraction_rules.xml`, `AndroidManifest.xml`, `app/build.gradle.kts`, `AuthAccessControlAndTransferTest.kt`
2. **`fix(transfer): prevent stream leaks and paginate full history exports`**
   - `HistoryDao.kt`, `HistoryRepository.kt`, `QrDataTransferManager.kt`, `QrExportManager.kt`, `ContainerExporter.kt`, `ImportExportViewModel.kt`, `ImportExportScreen.kt`, `GoogleSheetsTransferSection.kt`, `QrSwiftRobolectricIntegrationTest.kt`
3. **`fix(ai,camera): eliminate LocalLlm release race and harden lifecycle/cancellation`**
   - `LocalLlm.kt`, `AssistantEngine.kt`, `AssistantViewModel.kt`, `PhotoLabeler.kt`, `ContainerTextRecognizer.kt`, `MlKitProductAnalyzer.kt`, `BackgroundImageStore.kt`, `ScannerScreen.kt`, `ScanToSelectCameraOverlay.kt`, `AssistantLogicTest.kt`, `LocalLlmLifecycleTest.kt`
4. **`fix(security): harden Firestore rules, account deletion, cloud validation, and Worker`**
   - `firestore.rules`, `firestore.test.js`, `AuthRepository.kt`, `AppCheckHelper.kt`, `WebsiteCloudRepository.kt`, `cloudflare-worker/website-studio-worker.js`
5. **`chore(lint,ci): resolve API/typo warnings, document suppressions, and clean CI secrets`**
   - `NotificationSettingsSheet.kt`, `NotificationSettingsScreen.kt`, `ProductDetailSheet.kt`, `ProductFinderScreen.kt`, `ProductFinderRepository.kt`, `strings.xml`, `.gitignore`, `.github/workflows/release.yml`, `.github/workflows/tests.yml`

*(Optional 6th commit if you want the audit documents tracked in the repo: `docs(audit): add QR Swift audit and pre-commit reports` with `QR_SWIFT_AUDIT_REPORT.md` and `QR_SWIFT_PRE_COMMIT_REPORT.md`.)*

---

## 5. Remaining Risks

1. **Real `FirebaseSecurityRegressionTest` pending CI execution:** Must confirm **133/133** on GitHub Actions using `GOOGLE_SERVICES_JSON_BASE64`.
2. **Physical device QA pending (`NOT TESTED`):** CameraX scanning/rotation/torch, real Google Sign-In/Account Deletion, offline mode + >600-row exports, and on-device MediaPipe LLM inference/cancellation (checklist in `QR_SWIFT_AUDIT_REPORT.md` §10).
3. **Fresh-clone `debug.keystore`:** Gitignored by design; preserved intentionally.
4. **Cloudflare Worker deployment settings:** Set `STATS_API_KEY` and strict `ALLOWED_ORIGIN` before production deployment; consider Durable Objects for strictly atomic global counters.
5. **Non-blocking lint warnings (85):** Documented in `QR_SWIFT_AUDIT_REPORT.md` §7.

---

## 6. Exact Git & CI Commands (Run Only After Explicit Approval)

```bash
# 1. Create a feature branch (avoids triggering main.yml release build before CI passes)
git checkout -b fix/audit-repairs-and-security-hardening

# 2. Commit 1: Access control, lifecycle & backup rules
git add app/src/main/java/com/example/MainActivity.kt \
        app/src/main/java/com/example/QrSwiftApplication.kt \
        app/src/main/res/xml/backup_rules.xml \
        app/src/main/res/xml/data_extraction_rules.xml \
        app/src/main/AndroidManifest.xml \
        app/build.gradle.kts \
        app/src/test/java/com/example/AuthAccessControlAndTransferTest.kt
git commit -m "fix(access,lifecycle): allow guest container generation and restore update sync"

# 3. Commit 2: Import/export stream safety & complete paginated history export
git add app/src/main/java/com/example/data/local/HistoryDao.kt \
        app/src/main/java/com/example/data/local/HistoryRepository.kt \
        app/src/main/java/com/example/domain/qr/QrDataTransferManager.kt \
        app/src/main/java/com/example/domain/qr/QrExportManager.kt \
        app/src/main/java/com/example/domain/container/ContainerExporter.kt \
        app/src/main/java/com/example/ui/transfer/ImportExportViewModel.kt \
        app/src/main/java/com/example/ui/transfer/ImportExportScreen.kt \
        app/src/main/java/com/example/ui/transfer/GoogleSheetsTransferSection.kt \
        app/src/test/java/com/example/QrSwiftRobolectricIntegrationTest.kt
git commit -m "fix(transfer): prevent stream leaks and paginate full history exports"

# 4. Commit 3: LocalLlm race fix, ML Kit cancellation & CameraX/bitmap safety
git add app/src/main/java/com/example/domain/assistant/LocalLlm.kt \
        app/src/main/java/com/example/domain/assistant/AssistantEngine.kt \
        app/src/main/java/com/example/ui/assistant/AssistantViewModel.kt \
        app/src/main/java/com/example/domain/assistant/PhotoLabeler.kt \
        app/src/main/java/com/example/domain/container/ContainerTextRecognizer.kt \
        app/src/main/java/com/example/domain/product/MlKitProductAnalyzer.kt \
        app/src/main/java/com/example/data/appearance/BackgroundImageStore.kt \
        app/src/main/java/com/example/ui/scanner/ScannerScreen.kt \
        app/src/main/java/com/example/ui/product/ScanToSelectCameraOverlay.kt \
        app/src/test/java/com/example/AssistantLogicTest.kt \
        app/src/test/java/com/example/LocalLlmLifecycleTest.kt
git commit -m "fix(ai,camera): eliminate LocalLlm release race and harden lifecycle/cancellation"

# 5. Commit 4: Firestore rules, account deletion, cloud validation & Worker security
git add firestore.rules \
        firestore.test.js \
        app/src/main/java/com/example/data/auth/AuthRepository.kt \
        app/src/main/java/com/example/data/firebase/AppCheckHelper.kt \
        app/src/main/java/com/example/data/website/WebsiteCloudRepository.kt \
        cloudflare-worker/website-studio-worker.js
git commit -m "fix(security): harden Firestore rules, account deletion, cloud validation, and Worker"

# 6. Commit 5: Lint polish & CI secret cleanup
git add app/src/main/java/com/example/ui/notifications/NotificationSettingsSheet.kt \
        app/src/main/java/com/example/ui/notifications/NotificationSettingsScreen.kt \
        app/src/main/java/com/example/ui/product/ProductDetailSheet.kt \
        app/src/main/java/com/example/ui/product/ProductFinderScreen.kt \
        app/src/main/java/com/example/data/product/ProductFinderRepository.kt \
        app/src/main/res/values/strings.xml \
        .gitignore \
        .github/workflows/release.yml \
        .github/workflows/tests.yml
git commit -m "chore(lint,ci): resolve API/typo warnings, document suppressions, and clean CI secrets"

# Optional Commit 6: Audit documentation (only if desired in repo)
# git add QR_SWIFT_AUDIT_REPORT.md QR_SWIFT_PRE_COMMIT_REPORT.md
# git commit -m "docs(audit): add QR Swift audit and pre-commit reports"

# 7. Push feature branch and open PR to trigger tests.yml (NOT main.yml release build)
git push -u origin fix/audit-repairs-and-security-hardening
gh pr create --base main --head fix/audit-repairs-and-security-hardening \
  --title "fix: complete QR Swift audit repairs and security hardening" \
  --body "Runs Unit Tests CI with GOOGLE_SERVICES_JSON_BASE64 to confirm 133/133 passing tests before merging to main."
```

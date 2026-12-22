# QR Swift — Complete Audit, Repair & Production Verification Report

- **Repository:** `magicface-sys/qr-swift-updates-RELEASE`
- **Branch / Base Commit:** `main` (`0734920`)
- **Application ID:** `com.aistudio.qrswift.kxvpqm` (preserved)
- **Version:** `versionCode = 11`, `versionName = "2.5.0"` (preserved)
- **SDK Targets:** `minSdk = 24`, `targetSdk = 36`, `Java 11` (preserved)
- **Audit Date:** 2026-12-22
- **Report Scope:** Full audit, bug fixes, security hardening, Firestore Emulator verification, Cloudflare Worker smoke tests, build/lint/unit-test validation, and physical-device QA checklist.

> **Status Legend**
> - `FIXED & VERIFIED` — Issue fixed and verified by automated build, lint, unit/UI test, emulator, or runtime smoke check.
> - `FIXED, NOT FULLY VERIFIED` — Issue fixed and verified statically/partially, but full end-to-end verification requires an unavailable external secret or physical device.
> - `FAILED` — Verification failed for a real defect.
> - `NOT TESTED` — Could not be executed in this environment (documented explicitly).
> - `BLOCKED` — Execution blocked by missing external secret, credential, emulator, or device.

---

## 1. Bugs & Blockers Identified

| # | Area | Severity | Bug Description | Status |
|---|------|----------|-----------------|--------|
| 1 | Access Control (`MainActivity.kt`) | High | Guest users tapping **Generate Container** were incorrectly blocked by the Auth Gate despite `GENERATE_CONTAINER` being permitted in Guest Mode. | `FIXED & VERIFIED` |
| 2 | Background Sync (`QrSwiftApplication.kt`) | High | `UpdateScheduler.sync` was no longer wired to `TIPS_UPDATES` notification preferences in `Application.onCreate()`. `QrDataTransferManager` stale temp files were not cleaned at startup. | `FIXED & VERIFIED` |
| 3 | Import/Export Resource Leaks (`QrDataTransferManager.kt`, `ImportExportViewModel.kt`, `ImportExportScreen.kt`) | High | Import `InputStream` and export `OutputStream` handles were not reliably closed on empty history, exceptions, or cancellation. Partial temp files could linger on failure. | `FIXED & VERIFIED` |
| 4 | `LocalLlm` Concurrency, Race & Cancellation (`LocalLlm.kt`, `AssistantViewModel.kt`, `AssistantEngine.kt`) | High | Manual `engineLock` allowed `release()` from `AssistantViewModel.onCleared()` to close an actively executing `LlmInference` native handle during `generateResponse()`. `runCatching` swallowed `CancellationException`. Local LLM output bypassed `AiSafetyGuard.sanitizeAssistantOutput`. | `FIXED & VERIFIED` *(native model inference on device remains `NOT TESTED`)* |
| 5 | History Export 500-Row Limit (`HistoryDao.kt`, `HistoryRepository.kt`, `ImportExportViewModel.kt`, `ImportExportScreen.kt`, `GoogleSheetsTransferSection.kt`) | High | `ImportExportViewModel` used `historyRepository.observeHistory()` (`LIMIT 500`) for file exports, Google Sheets sync, record counts, and duplicate detection. `getAllSnapshot()` also capped at `LIMIT 2000`. Records older than 500 were silently omitted. | `FIXED & VERIFIED` |
| 6 | Coroutine Cancellation & Temp File Leaks (`PhotoLabeler.kt`, `ContainerTextRecognizer.kt`, `ContainerExporter.kt`, `QrExportManager.kt`, `MlKitProductAnalyzer.kt`) | Medium | `runCatching` swallowed `CancellationException`; ML Kit Task bridges lacked `.addOnCanceledListener`; export helpers did not delete partial temp files on error/cancel. | `FIXED & VERIFIED` |
| 7 | Backup & Data Extraction Rules (`backup_rules.xml`, `data_extraction_rules.xml`) | High | Excluded database names referenced `qr_swift.db*` instead of the actual Room database `qr_swift_local.db*` defined in `AppDatabase.kt`. | `FIXED & VERIFIED` |
| 8 | Cloudflare Worker Security & Abuse Protection (`cloudflare-worker/website-studio-worker.js`) | High | Lacked method guards (`405`), JSON `Content-Type` validation (`415`), 4 KB body cap (`413`), prototype-pollution guards, path sanitization, bounded `pages` map, rate limiting (`429`), optional `STATS_API_KEY` auth (`401`), proxy error handling (`502`) & `redirect: "manual"`, KV error handling (`503`), and security headers. | `FIXED & VERIFIED` |
| 9 | Firestore Rules & Account Deletion (`firestore.rules`, `firestore.test.js`, `AuthRepository.kt`) | High | `match /devices/{deviceId}` combined `allow get, list` with `isValidId(deviceId)`. `AuthRepository.deleteAccount()` did not clean up owned subcollections before deleting `users/{uid}`. | `FIXED & VERIFIED` *(Firestore Emulator 5/5 passed; live account deletion on device `NOT TESTED`)* |
| 10 | Buildability, Auth Safety & CI Hygiene (`AuthRepository.kt`, `.gitignore`, `.github/workflows/release.yml`, `.github/workflows/tests.yml`) | Medium | Direct `R.string.default_web_client_id` broke compilation without `app/google-services.json`. Missing `NoCredentialException` catches. `app/google-services.json` was missing from `.gitignore`. Workflows lacked `if: always()` cleanup of temporary Firebase/keystore files. | `FIXED & VERIFIED` |
| 11 | Website Cloud Sync Validation (`WebsiteCloudRepository.kt`) | Medium | Validated `json.length` (UTF-16 chars) instead of UTF-8 byte size against Firestore's `MAX_PAYLOAD_BYTES` limit; did not restrict `publishedUrl` to `https://`. | `FIXED & VERIFIED` |
| 12 | Bitmap / CameraX Lifecycle Safety (`BackgroundImageStore.kt`, `ScannerScreen.kt`, `ScanToSelectCameraOverlay.kt`) | Medium | Missing `finally` bitmap recycle / `ImageProxy.close()`, unchecked `compress()` return value, unguarded CameraX `ListenableFuture` listeners after `onDispose`, missing `buffer.remaining() >= width * height` check. | `FIXED & VERIFIED` |
| 13 | API Compatibility, Deprecations & Lint (`NotificationSettingsSheet.kt`, `NotificationSettingsScreen.kt`, `ProductDetailSheet.kt`, `ProductFinderScreen.kt`, `ProductFinderRepository.kt`, `strings.xml`, `AppCheckHelper.kt`, `AuthRepository.kt`, `AndroidManifest.xml`, `app/build.gradle.kts`) | Low | Unguarded API 26 notification intent (`InlinedApi`), deprecated Material icons, stale User-Agent `"QRSwift/1.1.0"`, repeated word typo `"Built-in in-app"`, redundant `android:label`, undocumented intentional lint warnings (`ApplySharedPref`, `DiscouragedApi`, `UseKtx` on `commit()`). | `FIXED & VERIFIED` |
| 14 | Local `FirebaseSecurityRegressionTest` against real `google-services.json` | Blocker (External Secret) | `GOOGLE_SERVICES_JSON_BASE64` exists as a GitHub Actions secret (`2026-12-16T06:58:57Z`) and is **not** set in this local VM environment. Per strict rules, no dummy credential is claimed as real verification, and changes are not committed/pushed without permission. | `BLOCKED` |

---

## 2. Root Cause of Each Key Issue

1. **Guest Generate Container block:** `MainActivity.kt` exempted `NOTIFICATION_SETTINGS` but omitted `GENERATE_CONTAINER` in `attemptedRestrictedDirectAccess`.
2. **Missing `UpdateScheduler.sync`:** Commit `e78727c` dropped the `notificationPreferences` collector; `QrDataTransferManager` lacked startup stale-file cleanup.
3. **Import/export stream leaks:** Stream closing was inconsistently split between UI, ViewModel, and manager, leaving early-return (`isEmpty()`), error, and cancel paths unclosed.
4. **`LocalLlm.release()` race condition:** `AssistantViewModel.onCleared()` calls `llm.release()` synchronously on the main thread. Blocking on `mutex` or holding a lock across `generateResponse()` risks ANR; closing `engine` outside a refcount risked native use-after-free while `generateResponse()` was running.
5. **500-row export omission:** `HistoryDao.observeAll()` is intentionally capped at 500 rows for smooth UI rendering, and `ImportExportViewModel` reused that same `Flow` for exports, Google Sheets sync, record counts, and duplicate detection.
6. **Backup DB mismatch:** XML exclusions targeted legacy `qr_swift.db*` after Room migrated to `qr_swift_local.db`.
7. **Cloudflare Worker gaps:** Unvalidated methods, headers, body sizes, and prototype-polluting object keys; no rate limiting, upstream error handling, or KV failure handling.
8. **Firestore `devices` list rule:** `allow get, list` shared a `deviceId`-scoped predicate invalid for collection `list` queries.
9. **CI & local secret isolation:** Real `app/google-services.json` is stored solely in GitHub secret `GOOGLE_SERVICES_JSON_BASE64`. `tests.yml` already decodes it cleanly without printing, and now cleans it up with `if: always()`.

---

## 3. Files Modified & Added

**41 files modified (`+812 / -226` lines) + 1 new test file**, zero existing features deleted, zero signing keys or credentials altered:

- **CI & Config:** `.github/workflows/release.yml`, `.github/workflows/tests.yml`, `.gitignore`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/strings.xml`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`
- **Core & Data:** `MainActivity.kt`, `QrSwiftApplication.kt`, `BackgroundImageStore.kt`, `AuthRepository.kt`, `AppCheckHelper.kt`, `HistoryDao.kt`, `HistoryRepository.kt`, `ProductFinderRepository.kt`, `WebsiteCloudRepository.kt`
- **Domain:** `AssistantEngine.kt`, `LocalLlm.kt`, `PhotoLabeler.kt`, `ContainerExporter.kt`, `ContainerTextRecognizer.kt`, `MlKitProductAnalyzer.kt`, `QrDataTransferManager.kt`, `QrExportManager.kt`
- **UI:** `AssistantViewModel.kt`, `NotificationSettingsScreen.kt`, `NotificationSettingsSheet.kt`, `ProductDetailSheet.kt`, `ProductFinderScreen.kt`, `ScanToSelectCameraOverlay.kt`, `ScannerScreen.kt`, `GoogleSheetsTransferSection.kt`, `ImportExportScreen.kt`, `ImportExportViewModel.kt`
- **Tests:** `AssistantLogicTest.kt`, `AuthAccessControlAndTransferTest.kt`, `QrSwiftRobolectricIntegrationTest.kt`, **new** `LocalLlmLifecycleTest.kt`
- **Backend / Rules:** `cloudflare-worker/website-studio-worker.js`, `firestore.rules`, `firestore.test.js`

---

## 4. Fixes Implemented (Including Final Blocker Pass)

### Previous Audit Pass (Retained & Re-verified)
- Guest access allowed for `GENERATE_CONTAINER` in `MainActivity.kt` (+ UI regression test).
- `UpdateScheduler.sync` restored + `qrDataTransferManager.cleanupStaleTempFiles()` wired in `QrSwiftApplication.kt`.
- `.use { ... }` stream ownership, `CancellationException` rethrow, and partial temp-file cleanup across import/export and ML Kit pipelines.
- `AiSafetyGuard.sanitizeAssistantOutput()` enforced on local LLM replies (+ 2 unit tests).
- `qr_swift_local.db*` fixed in `backup_rules.xml` and `data_extraction_rules.xml`.
- Hardened `cloudflare-worker/website-studio-worker.js` (405/415/413/400/401/429/502/503, prototype-pollution protection, bounded storage, hashed-IP rate limit, security headers).
- Split `match /devices/{deviceId}` into separate `get` and `list` rules in `firestore.rules`; updated `AuthRepository.deleteAccount()` to delete owned subcollections before deleting `users/{uid}`.
- Bitmap/CameraX lifecycle guards, API 26 notification intent guard, deprecated icons replaced, `BuildConfig.VERSION_NAME` User-Agent, `app/google-services.json` gitignored, `release.yml` cleanup step.

### Final Blocker Pass Additions
1. **`LocalLlm.ManagedEngine` (`LocalLlm.kt`, `LocalLlmLifecycleTest.kt`):**
   - Added reference-counted, non-blocking `internal class ManagedEngine<T : Any>` managing `create`, `acquire()`, `releaseUse()`, and `requestRelease()`.
   - If `release()` is called from main-thread `onCleared()` while `generate()` is active, it sets `pendingRelease = true` and returns immediately (**zero ANR, zero premature close**). The `finally` block in `generate()` decrements `inFlight` and closes the engine **outside** the lock once active calls reach 0.
   - Re-acquiring cancels a pending release on the live handle; releasing an idle/unused handle closes once (idempotently).
   - Verified with 3 deterministic unit tests in `LocalLlmLifecycleTest.kt`.
2. **Complete Paginated History Export (`HistoryDao.kt`, `HistoryRepository.kt`, `ImportExportViewModel.kt`, `ImportExportScreen.kt`, `GoogleSheetsTransferSection.kt`):**
   - Added deterministic `getPage(limit, offset)` (`ORDER BY createdAt DESC, id DESC`) and `getAllContents()` to `HistoryDao` (preserving `observeAll()` and `getAllSnapshot()` for compatibility).
   - Added `HistoryRepository.getAllForExport(pageSize = 500)` and `getAllContents()`.
   - Updated `ImportExportViewModel` to track `totalHistoryCount` via `observeCount()` and use `getAllForExport()` / `getAllContents()` for CSV/XLSX/PDF/PNG exports, share exports, Google Sheets sync, and import duplicate detection.
   - Updated `ImportExportScreen.kt` and `GoogleSheetsTransferSection.kt` to display `maxOf(totalHistoryCount, savedHistory.size)`.
   - Verified with a 625-row Robolectric regression test (including tied timestamps) in `QrSwiftRobolectricIntegrationTest.kt`.
3. **Firestore Security Emulator Verification (`firestore.test.js`):**
   - Added explicit assertions for owner `devices` `get`/`list` and cross-user `devices` `get`/`list`/`delete` denials.
   - Installed `firebase-tools@14` (Java 21 compatible) + `@firebase/rules-unit-testing` in an isolated scratch directory (zero repo pollution) and ran against `cloud-firestore-emulator-v1.19.8.jar`.
4. **CI Secret Verification (`.github/workflows/tests.yml`):**
   - Verified via `gh secret list` that `GOOGLE_SERVICES_JSON_BASE64` is configured in GitHub Actions (values never accessed/printed).
   - Verified `tests.yml` decodes the secret silently into `app/google-services.json` without logging it.
   - Added `Cleanup temporary Firebase config` step (`if: always()`) to `tests.yml` to remove `app/google-services.json` after every run.
5. **Lint Cleanup & Justified Suppressions:**
   - Fixed the genuine `Typos` warning in `strings.xml:145` (`"Built-in in-app Visual Search"` → `"Built-in Visual Search"`).
   - Added `@SuppressLint("ApplySharedPref")` + `@Suppress("UseKtx")` in `AppCheckHelper.kt` (synchronous `commit()` is required prior to App Check provider initialization) and logged when `commit()` returns `false`.
   - Added `@SuppressLint("DiscouragedApi")` in `AuthRepository.kt` (dynamic `getIdentifier` lookup enables compilation when `app/google-services.json` is absent).

---

## 5. Tests Executed

| Check | Command / Environment | Result |
|-------|----------------------|--------|
| Firestore Emulator Security Rules | `firebase-tools@14` `emulators:exec` (`cloud-firestore-emulator-v1.19.8.jar`) running `node --test firestore.test.js` | **PASS (5/5 tests, 0 failed)** |
| Cloudflare Worker Smoke Checks | Node ESM mock KV (15 security & functional assertions) | **PASS (`WORKER SMOKE CHECKS PASSED`)** |
| Android Lint | `./gradlew -I <mirror.init.gradle> :app:lintDebug --no-daemon --no-configuration-cache` | **PASS (`BUILD SUCCESSFUL in 3m 19s`, 0 errors, 85 warnings)** |
| Debug Build (ephemeral keystore) | `keytool` temp `debug.keystore` (removed via `trap`) + `:app:assembleDebug` | **PASS (`BUILD SUCCESSFUL in 46s`, `181M` debug APK)** |
| Unit & Robolectric Compose Tests | `:app:testDebugUnitTest` with CI dummy `app/google-services.json` (removed via `trap`) | **132 passed / 1 failed (`BLOCKED`) / 0 errors / 0 skipped** (133 total across 23 suites) |
| Secret Literal Scan | `rg` across all 41 modified files + `LocalLlmLifecycleTest.kt` | **PASS (0 matches)** |
| Real `FirebaseSecurityRegressionTest` | Requires real `GOOGLE_SERVICES_JSON_BASE64` secret (not available locally) | **`BLOCKED`** |
| Android Instrumentation / Physical Device QA | No emulator (`emulator` absent) or attached device (`adb devices` empty) | **`BLOCKED` / `NOT TESTED`** |

---

## 6. Actual Build Results

- **`:app:assembleDebug` (ephemeral `debug.keystore`, cleaned on exit):**
  - `BUILD SUCCESSFUL in 46s` (`39 actionable tasks: 3 executed, 36 up-to-date`).
  - Artifact: `app/build/outputs/apk/debug/app-debug.apk` (`181M`).
  - Note: On a fresh clone without a local gitignored `debug.keystore`, `:app:validateSigningDebug` stops until a debug keystore is provided at `${rootDir}/debug.keystore`. Signing configuration in `app/build.gradle.kts` was intentionally preserved.
- **Release APK/AAB:** Not built (per strict rules).

---

## 7. Actual Lint Results & Full Review of Warnings

- Task: `:app:lintDebug` → `BUILD SUCCESSFUL in 3m 19s`
- Report: `app/build/reports/lint-results-debug.xml` / `.html`
- Progression: **94 → 89 → 85 warnings, 0 errors**.

| Lint ID | Count | Disposition & Justification |
|---------|------:|-----------------------------|
| `UnusedResources` | 35 | **Retained** — includes template `colors.xml` entries, discontinued-but-retained Website Studio/notification strings, and `recaptcha_site_key` in `firebase_applet_config.xml` (public site key, not a private secret). Not deleted to avoid breaking dynamic lookups or retained features. |
| `GradleDependency` | 28 | **Retained** — major/minor library upgrades (Compose BOM, Room, CameraX, Lifecycle, etc.) intentionally deferred to avoid unintended breaking changes during an audit-fix pass. |
| `UseKtx` | 10 | **Retained** — stylistic KTX suggestions (`String.toUri`, `Bitmap.scale`, `createBitmap`, `SharedPreferences.edit`); non-buggy, deferred to avoid unnecessary churn. (11th instance in `AppCheckHelper.kt` suppressed with justification because `commit()` is required synchronously.) |
| `IconLauncherShape` | 5 | **Retained** — existing launcher PNG assets preserved to maintain UI/UX branding. |
| `PluralsCandidate` | 3 | **Reviewed** — `strings.xml:14` (`"100% offline"`) is a false positive; lines `187` (`%1$d cell(s)`) and `199` (`%1$d unread notifications`) are low-priority UX polish candidates deferred to avoid unnecessary API/resource churn. |
| `AndroidGradlePluginVersion` | 2 | **Retained** — Gradle/AGP upgrades deferred to avoid build-system risk. |
| `NewerVersionAvailable` | 1 | **Retained** — Kotlin Compose plugin version bump deferred. |
| `IconLocation` | 1 | **Retained** — existing `res/drawable/ic_qr_swift_mark.png` asset preserved. |
| `Typos` | 0 | **FIXED** (`strings.xml:145`: `"Built-in in-app"` → `"Built-in"`). |
| `ApplySharedPref` | 0 | **SUPPRESSED (justified)** in `AppCheckHelper.kt:51` — synchronous `commit()` ensures debug secret is written before App Check provider init. |
| `DiscouragedApi` | 0 | **SUPPRESSED (justified)** in `AuthRepository.kt:369` — dynamic `getIdentifier` lookup enables builds without `app/google-services.json`. |

---

## 8. Unit-Test & Emulator Results

Exact results from `app/build/test-results/testDebugUnitTest/TEST-*.xml`:

| Test Suite | Tests | Passed | Failed | Errors | Skipped | Duration | Status |
|------------|-------|--------|--------|--------|---------|----------|--------|
| `AppearanceCustomizationTest` | 7 | 7 | 0 | 0 | 0 | 0.073s | `PASS` |
| `AssistantLogicTest` *(+2 `AiSafetyGuard` tests)* | 22 | 22 | 0 | 0 | 0 | 0.095s | `PASS` |
| `AuthAccessControlComposeUiTest` *(+Guest Generate Container)* | 3 | 3 | 0 | 0 | 0 | 7.939s | `PASS` |
| `ContainerIdParserTest` | 18 | 18 | 0 | 0 | 0 | 0.088s | `PASS` |
| `ExampleRobolectricTest` | 2 | 2 | 0 | 0 | 0 | 0.155s | `PASS` |
| `ExampleUnitTest` | 1 | 1 | 0 | 0 | 0 | 0.000s | `PASS` |
| `FirebaseSecurityRegressionTest` | 5 | 4 | 1 | 0 | 0 | 14.949s | `BLOCKED` *(dummy JSON)* |
| `GoogleSheetsSecurityAndPayloadUnitTest` | 2 | 2 | 0 | 0 | 0 | 0.015s | `PASS` |
| `GoogleSheetsViewModelAndUiTest` | 2 | 2 | 0 | 0 | 0 | 0.988s | `PASS` |
| `LinkSafetyAnalyzerTest` | 9 | 9 | 0 | 0 | 0 | 0.007s | `PASS` |
| `LocalLlmLifecycleTest` *(new)* | 3 | 3 | 0 | 0 | 0 | 0.006s | `PASS` |
| `NotificationComposeUiTest` | 2 | 2 | 0 | 0 | 0 | 2.454s | `PASS` |
| `NotificationSettingsTest` | 5 | 5 | 0 | 0 | 0 | 0.004s | `PASS` |
| `NotificationSystemUnitAndMigrationTest` | 6 | 6 | 0 | 0 | 0 | 1.478s | `PASS` |
| `ProductFinderComposeUiTest` | 1 | 1 | 0 | 0 | 0 | 1.008s | `PASS` |
| `ProductFinderLogicTest` | 4 | 4 | 0 | 0 | 0 | 0.014s | `PASS` |
| `QrDataTransferAccuracyTest` | 3 | 3 | 0 | 0 | 0 | 0.490s | `PASS` |
| `QrSwiftComposeUiTest` | 5 | 5 | 0 | 0 | 0 | 8.941s | `PASS` |
| `QrSwiftDomainUnitTest` | 5 | 5 | 0 | 0 | 0 | 0.045s | `PASS` |
| `QrSwiftRobolectricIntegrationTest` *(+625-row export pagination)* | 9 | 9 | 0 | 0 | 0 | 4.789s | `PASS` |
| `QrTemplatesTest` | 11 | 11 | 0 | 0 | 0 | 0.013s | `PASS` |
| `UpdateCheckerTest` | 5 | 5 | 0 | 0 | 0 | 0.279s | `PASS` |
| `WebsiteStudioTest` | 3 | 3 | 0 | 0 | 0 | 9.277s | `PASS` |
| **TOTAL** | **133** | **132** | **1** | **0** | **0** | — | **1 `BLOCKED`** |

Sole failure detail (honestly reported, not disabled or spoofed):
- `FirebaseSecurityRegressionTest > legacy conflicting firebase-applet-config json is removed and google-services targets official project` (`FirebaseSecurityRegressionTest.kt:49`): `expected:<[gen-lang-client-0163749146]> but was:<[unit-test-project]>`. Pass condition requires the real `GOOGLE_SERVICES_JSON_BASE64` secret in GitHub Actions CI.

### Firestore Emulator Results (`firestore.test.js` — 5/5 PASS)
- `Guest (unauthenticated) access is strictly denied across all paths` — **PASS** (`3849 ms`)
- `Owner can create, read, update, and delete UserAccountProfile with strict schema` — **PASS** (`457 ms`)
- `Owner-isolated trusted devices, append-only security events, encrypted backups, and recovery metadata enforce strict validation` *(includes explicit owner `devices` `get`/`list` and cross-user `get`/`list`/`delete` denials)* — **PASS** (`582 ms`)
- `Rejects cross-user access, shadow fields, and future timestamps` — **PASS** (`195 ms`)
- `AI Website Studio projects enforce owner-only CRUD, strict schema, immutability, and payload limits` — **PASS** (`612 ms`)

---

## 9. Security Improvements

- **Firestore rules validated via real emulator (5/5 passing):** Confirmed guest denial, owner isolation, split `devices` `get`/`list` rules, append-only `securityEvents`, KDF iteration floor on `backups`, `recovery` docId restriction, shadow-field/future-timestamp rejection, and HTTPS-only URL checks.
- **Realtime Database & Storage verified default-deny:** `database.rules.json` (`.read: false`, `.write: false`) and `storage.rules` (`allow read, write: if false;`).
- **Backup exclusions corrected:** `qr_swift_local.db*` excluded from cloud backup and device transfer.
- **Account deletion cleanup:** `AuthRepository.deleteAccount()` best-effort deletes `devices`, `securityEvents`, `backups`, `websites`, and `securityState/recovery` before deleting `users/{uid}` and the Firebase Auth user.
- **Cloudflare Worker hardened & verified (15/15 checks):** Method/Content-Type/size/slug guards, prototype-pollution protection, bounded storage, privacy-preserving hashed-IP rate limiting, optional Bearer `STATS_API_KEY`, `redirect: "manual"`, error masking, and security headers.
- **AI output guardrails:** `AiSafetyGuard.sanitizeAssistantOutput()` enforced on local LLM responses.
- **CI secret cleanup:** Both `release.yml` and `tests.yml` remove temporary secret files (`app/google-services.json`, release keystore) with `if: always()`.
- **Clean workspace verified:** Zero secret literals in modified/new files; `app/google-services.json`, `debug.keystore`, and `firestore-debug.log` are all absent.

---

## 10. Device QA Checklist (`NOT TESTED` — No Physical Device / Emulator Attached)

Execute on at least one physical Android device (ideally API 24–25 and API 34–36) before Play Store release:

- [ ] **CameraX QR Scanning & Torch**
  - [ ] Grant camera permission, scan standard QR/URL/Unicode (Hindi, Urdu, emoji) codes, confirm rapid-duplicate cooldown works.
  - [ ] Deny camera permission and verify gallery decoding + Settings fallback work cleanly.
  - [ ] Rapidly rotate screen / navigate away from Scanner and Scan-to-Select overlays while camera initializes — confirm zero crashes (`RejectedExecutionException` / `IllegalStateException`).
  - [ ] Toggle flash/torch on & off and confirm torch turns off on exit.
- [ ] **Guest Mode & Access Control**
  - [ ] Verify guest can generate individual QR codes, scan QR codes, change basic settings, open **Notification Settings**, and open **Generate Container** without hitting the Auth Gate.
  - [ ] Verify **Bulk QR**, **Import & Export**, **Theme Studio**, and **Product Finder** remain gated behind Sign-In.
- [ ] **Google Sign-In, Sign-Out & Account Deletion**
  - [ ] Sign in with a real Google account via Credential Manager (using release-like `google-services.json` and valid SHA-1/SHA-256 fingerprints).
  - [ ] Verify profile loads/updates, `devices` list query succeeds with no `PERMISSION_DENIED` errors, and sign-out clears session cleanly.
  - [ ] Test **Delete Account** (including fresh re-auth if `RecentLoginRequiredException` triggers) and verify Firestore `users/{uid}` and subcollections (`devices`, `securityEvents`, `backups`, `websites`, `securityState/recovery`) are deleted while local Room QR history remains intact.
- [ ] **Offline Functionality & History Export (>500 Records)**
  - [ ] Enable Airplane Mode: verify individual QR generation, scanning, Room history persistence, search, favorite/rename/delete, and offline Container QR generation work.
  - [ ] Seed >600 history records (e.g., via CSV import), verify header & export card display true total count (>500), export CSV/XLSX/PDF/PNG ZIP, and confirm **all** >600 rows are exported with zero truncation and UTF-8 accuracy.
  - [ ] Re-import the exported CSV with **Skip Duplicates** enabled and confirm records older than row 500 are detected as duplicates.
  - [ ] Verify backup/restore excludes `qr_swift_local.db*`.
- [ ] **MediaPipe Local LLM Inference & Lifecycle**
  - [ ] Import a valid Gemma `.task` model (>50 MB); cancel mid-import and verify `.tmp` file is removed.
  - [ ] Run generation, tap **Clear Chat** mid-generation (confirm cancellation emits no fake error bubble), and navigate back / close screen while generating (confirm zero native crash / ANR from `LocalLlm.release()`).
  - [ ] Confirm secret-like output or password/OTP solicitation is sanitized by `AiSafetyGuard`.
  - [ ] Remove the model and verify fallback FAQ/rule assistant still responds normally.
- [ ] **App Updates & Notification Settings**
  - [ ] Toggle `TIPS_UPDATES` off and on; verify WorkManager job cancels/schedules via `adb shell dumpsys jobscheduler`.
  - [ ] On API 24–25 (if available), tap system notification settings link and verify fallback to `ACTION_APPLICATION_DETAILS_SETTINGS`.

---

## 11. Remaining Issues & Production-Readiness Assessment

### Remaining Items
1. **`FirebaseSecurityRegressionTest` (`BLOCKED` locally):** Requires real `GOOGLE_SERVICES_JSON_BASE64` secret in GitHub Actions CI. Current unit test total is **132/133** (1 `BLOCKED`, 0 real defects).
2. **Physical Device QA (`NOT TESTED`):** Complete the checklist in §10 on physical hardware.
3. **Fresh-clone `debug.keystore` (`BLOCKED` for local signing):** Gitignored by design; preserved per strict signing rules.
4. **Cloudflare Worker production settings:** Set `STATS_API_KEY` and strict `ALLOWED_ORIGIN` before deployment; consider Durable Objects for strictly atomic global counters if traffic scales.
5. **Non-blocking lint warnings (85):** Documented in §7.

### Production-Readiness Verdict
**`READY FOR CI & DEVICE STAGING — NOT YET CLEARED FOR FINAL PLAY STORE RELEASE.`**

- All code-level blockers identified in the audit (`LocalLlm.release()` race condition, 500-row `HistoryDao` export omission, Firestore `devices` `get`/`list` rule verified 5/5 on the real emulator, backup DB exclusion, stream/cancellation leaks, Cloudflare Worker hardening, `UpdateScheduler.sync`, guest `GENERATE_CONTAINER` access, and CI cleanup) are **`FIXED & VERIFIED`**.
- To clear the final Play Store release gate:
  1. Push changes (with user approval) and run GitHub Actions `Unit Tests` workflow using the real `GOOGLE_SERVICES_JSON_BASE64` secret to confirm **133/133** passing unit tests.
  2. Complete the §10 physical-device QA checklist.
  3. Only then trigger a signed release APK/AAB build.

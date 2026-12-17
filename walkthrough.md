# Security Summary

**Reviewed Files**: 26
**Issues Resolved**: 7

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Conflicting Legacy Firebase Config | `firebase-applet-config.json` (removed) | 1–11 | An unused root web config containing an older conflicting Firebase project's web API key and OAuth client ID remained in the repository root. | Medium | Fixed | Deleted the unused `firebase-applet-config.json` file and added it to `.gitignore`; documented rotation/deletion of the unused legacy web key in Google Cloud Console. |
| Production App Check Attestation | `app/src/main/java/com/example/data/firebase/AppCheckHelper.kt` | 52–70 | Release builds relied only on reCAPTCHA instead of native Google Play Integrity attestation. | High | Fixed | Added `firebase-appcheck-playintegrity` and switched non-debug builds to `PlayIntegrityAppCheckProviderFactory.getInstance()` while keeping `DebugAppCheckProviderFactory` (with synchronous `.commit()`) for debug/emulator testing. |
| Production Log PII & Token Exposure | `app/src/main/java/com/example/data/firebase/FirestoreErrorHandler.kt` | 29–56 | Unmasked user email, UID, and raw exception strings were written to `Log.e` even in release builds (`ProGuard` only stripped `v/d/i`). | Medium | Fixed | Added email/UID masking (`maskEmailForLogs`, `maskUserIdForLogs`), `/users/[UID]` path redaction, and API/Bearer token redaction in release diagnostics. |
| CI/CD Keystore Decode Bug & Missing Cleanup | `.github/workflows/main.yml` | 28 | Two keystore decode commands were concatenated on one line, risking workflow failure or malformed signing files, with no cleanup or pre-release security/test gate. | High | Fixed | Fixed the base64 decode step, added least-privilege `permissions: contents: read`, added secret hygiene checks + unit/security tests, and added `if: always()` temporary keystore cleanup. |
| Incomplete Git Secret Exclusions | `.gitignore` | 1–21 | Keystore extensions (`*.jks`, `*.keystore`, `*.p12`), service accounts, and local `.env.*` files were not excluded from version control. | Medium | Fixed | Expanded `.gitignore` to block all keystore formats, service account JSONs, admin SDK keys, `.env.*` files (except `.env.example`), release binaries, and `firebase-applet-config.json`. |
| Unvalidated URL Scheme in Rules & Browser Intent | `firestore.rules`, `app/src/main/java/com/example/ui/website/WebsiteEditorSubPanels.kt` | 40, 141 (`firestore.rules`); 375 (`WebsiteEditorSubPanels.kt`) | Firestore rules checked string length on `photoUrl` and `publishedUrl` without enforcing `https://`, and the live-site preview icon didn't re-check the scheme before launching `ACTION_VIEW`. | Medium | Fixed | Enforced `https://` scheme (or empty string) in `firestore.rules` and added an explicit `https://` scheme guard before calling `Intent.ACTION_VIEW`. |
| Unconfigured Backup Exclusions & Unprotected Unused Firebase Services | `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `storage.rules`, `database.rules.json` | All | Backup rules files were commented-out templates, and unused Firebase Storage / Realtime Database lacked explicit default-deny rule files in the repo. | Low | Fixed | Configured explicit `<exclude>` rules for the encrypted credential vault and local database, and added locked-down default-deny `storage.rules` and `database.rules.json`. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Firebase Project & Auth Isolation | `app/google-services.json`, `app/src/main/java/com/example/data/auth/AuthRepository.kt` | Verified official project `gen-lang-client-0163749146` and package `com.aistudio.qrswift.kxvpqm` with Google Sign-In via Credential Manager; zero OAuth `client_secret`, service account keys, or prohibited anonymous auth fallbacks exist in source. |
| Gemini AI Access | `app/src/main/java/com/example/domain/website/AiWebsiteEngine.kt`, `app/src/main/java/com/example/data/product/ProductFinderRepository.kt` | AI calls use Firebase AI Logic (`Firebase.ai`) gated by Firebase App Check; zero standalone Gemini Developer API keys are hardcoded or bundled. |
| Hosting Token Storage | `app/src/main/java/com/example/data/website/WebsiteCredentialVault.kt`, `app/src/main/java/com/example/data/website/HostingProviderAdapters.kt` | User hosting API tokens are encrypted device-locally via Android Keystore AES-256-GCM, excluded from backups/Firestore, and `Bearer` headers are redacted from HTTP error strings. |
| Zero-Trust Firestore Schema | `firestore.rules`, `firestore.test.js` | Enforces global default deny, strict owner-only CRUD (`/users/{userId}`), no user listing, bounded server timestamps, immutable identity fields, and strict key/type allowlists. |

---

## PoC Verification

### 1. Non-HTTPS URL & Cross-User Access in Firestore Rules

#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing URL scheme validation in database rules and external browser intent |
| Impact | Medium |
| Affected File | `firestore.rules:40`, `firestore.rules:141`, `app/src/main/java/com/example/ui/website/WebsiteEditorSubPanels.kt:375` |
| Test Scenario | Authenticated owner attempts to write `"publishedUrl": "javascript:alert(1)"` or `"http://insecure.example.com"` to `/users/{uid}/websites/site_bad_url`, or `"photoUrl": "javascript:alert(1)"` to `/users/{uid}`. |

#### How It Was Fixed
Added strict regular-expression validation in `firestore.rules` requiring non-empty `photoUrl` and `publishedUrl` fields to start with `https://`, and added an explicit `startsWith("https://", ignoreCase = true)` check before invoking `Intent(Intent.ACTION_VIEW, ...)` in the UI.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Client sends `set({ ..., publishedUrl: "javascript:alert(1)" })` to `/users/alice_123/websites/site_bad_url`. | Reaches `isValidWebsiteProject(incoming(), userId, siteId)` |
| 2 | `firestore.rules:141` evaluates `(data.publishedUrl == '' \|\| data.publishedUrl.matches('^https://.*'))`. | Expression evaluates to `false` |
| 3 | Firestore security rules engine rejects the write (`PERMISSION_DENIED`); verified by `firestore.test.js`. | **Handled Safely** |

#### Conclusion
**Fix Verified** - Neither non-HTTPS links nor script URIs can be stored in Firestore user/website documents or launched by the live-site preview button.

---

### 2. Unmasked PII & Token Leakage in Release Error Diagnostics

#### Summary
| Field | Value |
|---|---|
| Issue Type | Sensitive diagnostic logging in production builds |
| Impact | Medium |
| Affected File | `app/src/main/java/com/example/data/firebase/FirestoreErrorHandler.kt:29-56` |
| Test Scenario | A Firestore write failure occurs in a release build (`BuildConfig.DEBUG == false`) for signed-in user `munesh@qrswift.app` with an exception string containing `"Bearer secret_tok_abc123"` or an `AIza...` string. |

#### How It Was Fixed
`handleFirestoreError` now masks email addresses (`m***@qrswift.app`), truncates UIDs (`uid_***89`), replaces `/users/<uid>` path segments with `/users/[UID]` in release builds, and strips credential/Bearer patterns via `redactSensitiveLogText` before writing to `Log.e`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `handleFirestoreError(err, OperationType.WRITE, "users/alice_123/websites/site_1")` is invoked. | Enters error serializer |
| 2 | `maskEmailForLogs`, `maskUserIdForLogs`, and `redactSensitiveLogText` run when `!BuildConfig.DEBUG`. | Email masked, path anonymized, token patterns replaced with `[REDACTED]` |
| 3 | `Log.e("FirestoreError", ...)` emits only redacted metadata; verified in `FirebaseSecurityRegressionTest`. | **Handled Safely** |

#### Conclusion
**Fix Verified** - User emails, full UIDs, and accidental token strings are never written in plaintext to release system logs.

---

### 3. Production App Check Enforcement & CI/CD Keystore Cleanup

#### Summary
| Field | Value |
|---|---|
| Issue Type | Production attestation provider & CI/CD secret lifecycle |
| Impact | High |
| Affected File | `app/src/main/java/com/example/data/firebase/AppCheckHelper.kt:55-60`, `.github/workflows/main.yml:24-66` |
| Test Scenario | Release APK (`!BuildConfig.DEBUG`) initializes Firebase App Check; CI workflow decodes signing keystore and encounters a build failure. |

#### How It Was Fixed
Release builds now install `PlayIntegrityAppCheckProviderFactory.getInstance()` directly in `configureAppCheck`, while debug builds retain synchronous `.commit()` of the harness debug token. The GitHub Actions workflow fixes the broken decode syntax line, validates secrets without echoing them, runs all unit/security tests first, and deletes `$RUNNER_TEMP/qr-swift-release-new.jks` in an `if: always()` step.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | `MainActivity.onCreate()` calls `configureAppCheck(this, intent)` before `setContent`. | Initializes `FirebaseApp` if needed |
| 2 | Release path (`!isDebugBuild`) installs `PlayIntegrityAppCheckProviderFactory.getInstance()`. | Hardware-backed Play Integrity attestation active |
| 3 | In CI, `Cleanup Temporary Keystore` runs with `if: always()` regardless of build pass/fail. | Temporary `.jks` removed from runner disk |

#### Conclusion
**Fix Verified** - Production builds enforce Play Integrity App Check attestation and CI runners never leave decoded signing keystores behind.

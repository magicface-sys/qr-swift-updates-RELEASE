# QR Swift

Android QR studio built with Kotlin and Jetpack Compose: generate, scan, bulk-export and check QR codes.

## Features
- **Generator:** text, URL, Unicode; error-correction levels; PNG save/share; one-tap templates (Wi-Fi, UPI, vCard, SMS, location, email).
- **Scanner:** live CameraX scanning and gallery images; result sheet with copy/share/select.
- **Link safety:** offline checks for shorteners, plain HTTP, IP hosts, look-alike (punycode) domains, credentials-in-URL, brand impersonation and odd ports.
- **Bulk studio:** import `.txt`/`.csv`, export ZIP or A4 PDF.
- **History:** local Room database.
- **Optional online features:** Google sign-in with cloud theme profile, Product Finder (Firebase AI Logic), Google Sheets import/export.

## Build
Requires JDK 17+ and the Android SDK.

```
./gradlew testDebugUnitTest      # unit tests
./gradlew assembleDebug          # debug APK (needs debug.keystore, see below)
```

`app/build.gradle.kts` signs debug builds with `debug.keystore` in the repo root, which is gitignored. Create one with:
`keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"`

Release builds need `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` and `app/google-services.json` (see `.github/workflows/main.yml`, which restores them from repository secrets). Never commit keystores or `google-services.json`.

## Publishing an update (and alerting users)
1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, merge to `main`.
2. Push a matching tag: `git tag v2.2.0 && git push origin v2.2.0`. `.github/workflows/release.yml` builds the signed APK and creates a **draft** GitHub Release with it attached. Releases are immutable, so check the draft and then press **Publish release** (files cannot be added after publishing).
3. Installed apps check `releases/latest` about once a day (WorkManager, `data/updates/`) and show a "QR Swift X is available" notification in the bell inbox and, if enabled, the status bar. Tapping it opens the release page. Pre-releases and drafts are ignored. Users can turn this off under Settings > Notifications > New app versions.

## Ads (Google AdMob)
QR Swift shows AdMob ads: a **rewarded video** that unlocks bulk QR generation (one watched video unlocks it for 10 minutes; if no ad is available the action just runs) and **interstitial pop-ups** at natural screen changes (at most one every 2 minutes, never in the first minute, never on the camera scanner, bulk, sign-in or profile screens). A consent form (Google UMP) is shown where required (EEA/UK), with "Ad privacy options" in Settings > Privacy.

Set it up (AdMob is for apps; AdSense is for websites):
1. In admob.google.com add the app, then create one **Rewarded** and one **Interstitial** ad unit.
2. Add three GitHub repository secrets: `ADMOB_APP_ID` (`ca-app-pub-...~...`), `ADMOB_REWARDED_ID` and `ADMOB_INTERSTITIAL_ID` (`ca-app-pub-.../...`). Locally you can pass them as Gradle properties (`-PADMOB_APP_ID=...`) or environment variables.
3. Debug builds, and release builds without these values, use Google's **test IDs** (no revenue, safe to click). Never click your own live ads.
4. In Play Console mark the app as **Contains ads**, update the Data safety form (advertising ID / device identifiers) and the privacy policy.

## Firebase
Security rules are in `firestore.rules` (default deny, owner-only, validated schemas). Rules tests: `firestore.test.js` (run with the Firebase emulator). Enforce App Check for Firestore and AI Logic in the Firebase console and set a production `recaptcha_site_key`.

## Release docs
`release_assets/` holds the Play Store listing kit and a privacy policy draft. Review both against the final build before publishing.

## Known follow-ups
- `ZeroKnowledgeCryptoManager` (encrypted backup, recovery codes) and the Firestore rules for `devices`, `securityEvents`, `backups` and `securityState` are not used by any screen yet. Either wire them up (and update the privacy policy) or remove them. If recovery codes ship, replace the single salted SHA-256 with a slow KDF; 8-character codes are only ~40 bits.
- `firebase-appcheck-debug` is an `implementation` dependency because `AppCheckHelper.kt` references it from main sources; moving it to `debugImplementation` requires a debug/release source split.
- Several screens exceed 800 lines (`ProductFinderScreen`, `BulkScreen`, `HomeScreen`, `MainActivity`) and are candidates for splitting.
- Dependency versions (Compose BOM, OkHttp, Room) are behind current releases.

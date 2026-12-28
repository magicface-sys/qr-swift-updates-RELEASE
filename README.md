# BigBee Picker

Android QR studio built with Kotlin and Jetpack Compose: generate, scan, bulk-export and check QR codes.

## Features
- **Generator:** text, URL, Unicode; error-correction levels; PNG save/share; one-tap templates (Wi-Fi, UPI, vCard, SMS, location, email).
- **Scanner:** live CameraX scanning and gallery images; result sheet with copy/share/select.
- **Link safety:** offline checks for shorteners, plain HTTP, IP hosts, look-alike (punycode) domains, credentials-in-URL, brand impersonation and odd ports.
- **Bulk studio:** import `.txt`/`.csv`, export ZIP or A4 PDF.
- **History:** local Room database.
- **Optional online features:** Google sign-in with cloud theme profile, Product Finder (Firebase AI Logic), Google Sheets import/export.

## Appearance (v2.3.0)

Settings > Customize Themes now also lets users pick a **font**, scale **text size** (85-130%) and set a
**custom background image** (with an adjustable dim overlay). These three are device-local: the image is copied
(downsampled to 1600px) into app-private storage, never uploaded, and the choices are preserved across Google sign-in.

## Generate Container (v2.4.0)

Home > **Generate Container** turns container IDs into QR codes, 500+ at a time (up to 2,000).
- Input: photos (gallery or camera, read on-device with ML Kit OCR, nothing is uploaded) or pasted/typed text.
- IDs split over two lines are rejoined, e.g. `TMP-2185598608-FMCG-A` + `-093406-13` becomes `TMP-2185598608-FMCG-A-093406-13`.
- Strict detection: only real container IDs are picked up. Hyphenated references with 4+ parts starting with a letter (`GP25-GU-BC-E4758`, `TMP-2185596900-FMCG-N C-093647-5`) and ISO 6346 numbers (check digit must be valid). Names, dates, times, UID numbers and bin locations such as `Z-16-A-15` are ignored.
- Customise colours, dot style, error correction, size, margin and an optional ID caption under each QR.
- **View QR codes here** shows every QR as a list inside the app (searchable, tap to enlarge), so nothing has to be downloaded.
- Export as a ZIP of PNGs, a printable A4 PDF sheet, or share the ZIP.

## Product lookup by barcode (phase 1)

Product Finder > **Barcode / SKU** looks products up locally first, then in the free Open Food / Beauty / Products / Pet Food Facts databases (one at a time, no paid or AI service).
- Barcodes are validated (EAN-8, EAN-13, UPC-A, UPC-E, GTIN-14, check digit, leading zeros kept). A valid barcode that no database has shows **Product Not Found**, never "invalid".
- Results are saved on the phone (Room) and work offline. Each source's answer is kept separately. Manufacturer and MRP are never guessed; missing values show "Not listed".
- Results are labelled **Community database result**, **Offline cached** or **User-entered**. Nothing is labelled GS1 verified. Open Facts data is under ODbL; images CC BY-SA.
- Not found: **Add product manually** (saved on this phone only, never overwritten by community data) or add it to Open Facts.
- Not in this phase: Google Sheets product sync, WorkManager background sync, product image picker.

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
3. Installed apps check `releases/latest` about once a day (WorkManager, `data/updates/`) and show a "BigBee Picker X is available" notification in the bell inbox and, if enabled, the status bar. Tapping it opens the release page. Pre-releases and drafts are ignored. Users can turn this off under Settings > Notifications > New app versions.

## Remote control (admin app)

Maintenance mode, forced updates, per-feature switches and push announcements are controlled from a separate admin app. See [docs/ADMIN_SETUP.md](docs/ADMIN_SETUP.md).

## Firebase
Security rules are in `firestore.rules` (default deny, owner-only, validated schemas). Rules tests: `firestore.test.js` (run with the Firebase emulator). Enforce App Check for Firestore and AI Logic in the Firebase console and set a production `recaptcha_site_key`.

## Release docs
`release_assets/` holds the Play Store listing kit and a privacy policy draft. Review both against the final build before publishing.

## Known follow-ups
- `ZeroKnowledgeCryptoManager` (encrypted backup, recovery codes) and the Firestore rules for `devices`, `securityEvents`, `backups` and `securityState` are not used by any screen yet. Either wire them up (and update the privacy policy) or remove them. If recovery codes ship, replace the single salted SHA-256 with a slow KDF; 8-character codes are only ~40 bits.
- `firebase-appcheck-debug` is an `implementation` dependency because `AppCheckHelper.kt` references it from main sources; moving it to `debugImplementation` requires a debug/release source split.
- Several screens exceed 800 lines (`ProductFinderScreen`, `BulkScreen`, `HomeScreen`, `MainActivity`) and are candidates for splitting.
- Dependency versions (Compose BOM, OkHttp, Room) are behind current releases.

## Smart Detectors hub

Home > **Smart Detectors** (works for guests too). One screen, three detectors:

- **F/V SKU**: fresh produce SKUs (8 digit), pack weight, stacking group (`FV_FM`, `FV_SM`, `FV_Bulk`, `Leafy_HV`, `CutVeg`). 100 SKUs are built in (`app/src/main/assets/sku_seed.txt`, `SKU | name | group`).
- **FMCG / CF SKU**: EAN/UPC barcodes and product names. Unknown valid barcodes are looked up once in the free Open Facts databases and saved for offline use.
- **Bin**: bin codes such as `Z-16-A-15`. Save SKUs, EANs and container IDs into a bin; container IDs found in a photo can be sent to the Container Generator.

Lookup works both ways: a code returns the name, pack size, brand, group and linked EANs; a name returns every matching SKU/EAN (case-insensitive, partial, typo tolerant). Input can be typed, a camera photo, a gallery photo or screenshot, or text/links/images shared to BigBee Picker from other apps. Text is read on the phone with ML Kit. Data lives in the `sku_items` and `bin_assignments` tables (database version 6).

### Learning and admin dashboard

The hub remembers which product you picked for a photo or text, so the same text resolves first next time (on the phone, text only). Two opt-in switches (off by default, sign-in needed) share usage insights with the admin or offer confirmed matches for approval. Approved links are downloaded by every phone. The admin web dashboard lives in `admin-web/` and is set up in `docs/ADMIN_SETUP.md`, section M.

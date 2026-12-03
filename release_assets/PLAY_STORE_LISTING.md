# QR Swift — Google Play Store Release & Listing Kit

> **Note:** Developer-owned account details, legal URLs, and keystore credentials are intentionally marked as `[DEVELOPER_INPUT_REQUIRED]` so no false company data is invented.

---

## 1. Release Build Configuration

| Field | Value |
| --- | --- |
| **App Name** | QR Swift |
| **Developer** | MUNESH |
| **Support Email** | `muviz@hotmail.com` |
| **Application ID** | `com.aistudio.qrswift.kxvpqm` *(update to your own reverse-domain ID before first Play Console upload if desired)* |
| **Version Name** | `1.1.0` |
| **Version Code** | `2` |
| **Min SDK** | `24` (Android 7.0) |
| **Target SDK** | `36` (Android 16) |
| **R8 Code Shrinking** | Enabled (`isMinifyEnabled = true`) |
| **Resource Shrinking** | Enabled (`isShrinkResources = true`) |

---

## 2. Store Listing Copy

### App Title (8 / 30 characters)
`QR Swift`

### Short Description (78 / 80 characters)
`Fast, 100% offline QR generator, live camera scanner, bulk ZIP/PDF & history.`

### Full Description
QR Swift, developed by MUNESH, is a fast, privacy-first, completely offline QR code studio designed for everyday speed and professional bulk workflows.

**Private & Offline by Design**
- Runs 100% locally on your device — zero internet permission required.
- No analytics, no tracking SDKs, no cloud uploads, and no accounts.
- Scanned links never open automatically; you always inspect and confirm URLs before opening them.

**QR Code Generator**
- Create crisp QR codes from plain text, URLs, multiline notes, Hindi, Urdu, Unicode, and emojis.
- Live instant preview as you type with UTF-8 byte counter and selectable error correction (L, M, Q, H).
- Save high-resolution PNG images directly to your gallery, share via Android share sheet, or copy content with one tap.

**Real-Time & Gallery QR Scanner**
- Fast CameraX viewfinder with flashlight toggle and automatic duplicate-scan cooldown.
- Scan QR codes from existing photos using Android's zero-permission Photo Picker.
- Native text selection on decoded results: long-press and drag handles to select partial text, tap Select All, copy, share, or regenerate while preserving exact line breaks and formatting.

**Bulk QR Studio (500+ Entries)**
- Generate hundreds of QR codes from line-by-line input or imported `.txt` and `.csv` files.
- Automatic duplicate detection, input validation, and clear per-line error reporting.
- Preview and save individual PNGs, or export the entire batch to a ZIP archive or printable multi-page A4 PDF sheet with live progress and instant cancellation.

**Local History**
- Automatically stores scans and saved creations in an on-device Room database.
- Search, filter by scanned or generated, delete single items, or clear all history anytime.

### Recommended Category & Tags
- **App Category:** Tools (Productivity secondary)
- **Tags:** QR Code, Scanner, Generator, Utility, Offline

---

## 3. Store Graphic Assets

| Asset | File Path | Specification |
| --- | --- | --- |
| **App Icon (Play Store)** | `release_assets/store_icon_512.png` | `512 × 512 px` PNG |
| **Feature Graphic** | `release_assets/feature_graphic_1024x500.png` | `1024 × 500 px` PNG |
| **Phone Screenshots** | `[DEVELOPER_INPUT_REQUIRED]` | Capture 4–8 screenshots from a real device or Android Emulator showing: (1) QR Generator Light & Dark, (2) Real-Time Scanner, (3) Native Text Selection Result Sheet, (4) Bulk Studio + ZIP/PDF Export, (5) Local History. |

---

## 4. Data Safety Declaration Guidance

Because QR Swift declares **no `INTERNET` permission** and contains **no analytics, ads, or network SDKs**:
- **Does your app collect or share any of the required user data types?** → **No**
- **Is all of the user data collected by your app encrypted in transit?** → Not applicable (no data collected or transmitted)
- **Data stored on device only:** Scan/generation history stays exclusively inside the app's private SQLite (Room) database and can be cleared at any time in the History tab or by uninstalling the app.

---

## 5. Permissions Declaration Guidance

| Permission | Declared? | Justification |
| --- | --- | --- |
| `android.permission.CAMERA` | Yes (Runtime) | Required only when the user opens the live QR camera scanner (`android.hardware.camera` marked `required="false"`). Users who deny camera permission can still generate QRs, use Bulk Studio, and scan gallery images via Photo Picker. |
| `android.permission.INTERNET` | **No (Explicitly removed)** | Core app operates 100% offline. |
| `READ_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES` | **No** | Uses Android zero-permission Photo Picker (`PickVisualMedia`), Storage Access Framework (`OpenDocument` / `CreateDocument`), and scoped `MediaStore` writes. |

---

## 6. Content Rating Questionnaire Guidance

- **Category:** Reference, News, or Educational / Utility / Productivity
- **Violence, Sexual Content, Profanity, Controlled Substances, Gambling:** None
- **User-generated content shared online / Social features / Location sharing / Digital purchases:** No
- **Expected Rating:** Everyone (ESRB) / PEGI 3 / USK 0

---

## 7. Secure Release Signing Key Setup & Backup

Never commit keystores or passwords to source control. Generate your upload keystore locally:

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

Then set environment variables in your secure local/CI shell before running `gradle :app:bundleRelease`:

```bash
export KEYSTORE_PATH="/secure/path/to/my-upload-key.jks"
export STORE_PASSWORD="<your-store-password>"
export KEY_PASSWORD="<your-key-password>"
gradle :app:bundleRelease
```

**Backup Checklist:**
1. Store `my-upload-key.jks` in an encrypted password manager or hardware-encrypted offline vault.
2. Enroll in **Google Play App Signing** in Play Console so Google manages the final distribution key and allows upload key resets if ever lost.

---

## 8. Google Play Submission Checklist

- [ ] Confirm final `applicationId` matches your owned reverse-domain namespace (cannot be changed after first Play upload).
- [ ] Generate and securely back up your production upload keystore (`my-upload-key.jks`).
- [ ] Build signed release bundle (`gradle :app:bundleRelease`) and verify on a physical Android 14/15/16 device (camera focus, torch, gallery picker, PDF/ZIP SAF save, rotation).
- [ ] Host your finalized Privacy Policy (draft in `release_assets/PRIVACY_POLICY_DRAFT.md`) at a public HTTPS URL (`[DEVELOPER_PRIVACY_POLICY_URL]`).
- [ ] Fill developer contact details (Developer: `MUNESH`, Support Email: `muviz@hotmail.com`, `[DEVELOPER_WEBSITE_OPTIONAL]`) in Play Console.
- [ ] Upload `store_icon_512.png`, `feature_graphic_1024x500.png`, and at least 2 phone screenshots (1080×1920 or 1080×2400).
- [ ] Complete Data Safety ("No data collected or shared"), Content Rating, Target Audience, and App Access declarations.
- [ ] Run a Closed or Internal Test track release before promoting to Production.

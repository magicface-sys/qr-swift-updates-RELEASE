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
`Fast QR generator, scanner & bulk studio with link-safety checks. Works offline.`

### Full Description
QR Swift, developed by MUNESH, is a fast, privacy-first QR code studio designed for everyday speed and professional bulk workflows. The core features work fully offline; optional online features are clearly labelled and only run when you choose them.

**Private by Design**
- QR generation, scanning, bulk export and history run locally on your device.
- No ads and no tracking SDKs.
- Scanned links never open automatically; you always inspect and confirm URLs first, and an offline link-safety check warns about shortened, look-alike or insecure links.
- Optional sign-in with Google enables encrypted cloud backup. Backups are encrypted on your device with a key only you hold (AES-256-GCM), so they cannot be read by the developer.
- Optional Product Finder and Google Sheets import/export send data to Google services only after you tap them.

**QR Code Generator**
- Create crisp QR codes from plain text, URLs, multiline notes, Hindi, Urdu, Unicode, and emojis.
- One-tap templates for Wi-Fi, UPI payments, contact cards (vCard), SMS, location and email.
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
- **Tags:** QR Code, Scanner, Generator, Utility, Link Safety

---

## 3. Store Graphic Assets

| Asset | File Path | Specification |
| --- | --- | --- |
| **App Icon (Play Store)** | `release_assets/store_icon_512.png` | `512 × 512 px` PNG |
| **Feature Graphic** | `release_assets/feature_graphic_1024x500.png` | `1024 × 500 px` PNG |
| **Phone Screenshots** | `[DEVELOPER_INPUT_REQUIRED]` | Capture 4–8 screenshots from a real device or Android Emulator showing: (1) QR Generator Light & Dark, (2) Real-Time Scanner, (3) Native Text Selection Result Sheet, (4) Bulk Studio + ZIP/PDF Export, (5) Local History. |

---

## 4. Data Safety Declaration Guidance

QR Swift declares the `INTERNET` permission and uses Firebase (Authentication, Firestore, App Check, AI Logic), Google Sign-In and the Google Sheets API. **Do not answer "No data collected".** Review each item against the final build and your Firebase configuration before submitting:

| Data | Collected? | Purpose | Notes |
| --- | --- | --- | --- |
| Name, email, profile photo (Google account) | Yes, only if the user signs in | Account management | Optional feature |
| User ID, device label/OS/app version | Yes, only if signed in | Account, security (trusted devices) | Stored in Firestore |
| Security events (login, device, import guard) | Yes, only if signed in | Fraud prevention / security | Stored in Firestore |
| Encrypted backup of history | Yes, only if user creates a backup | App functionality | Ciphertext only; developer cannot decrypt |
| Photos sent for Product Finder | Yes, only on explicit user action | App functionality | Processed by Google AI via Firebase AI Logic |
| Barcode/SKU entered in Product Finder | Yes, only on explicit user action | App functionality | Sent to public barcode catalogs and Google AI |
| Spreadsheet data | Only on explicit user action | App functionality | User's own Google account via Sheets API |

- **Encrypted in transit:** Yes (HTTPS/TLS for all network calls).
- **Users can request deletion:** Yes, in-app account deletion. Confirm this works end to end before declaring it.
- **Local-only data:** Scan/generation history stays in the app's private Room database unless the user creates a backup.

---

## 5. Permissions Declaration Guidance

| Permission | Declared? | Justification |
| --- | --- | --- |
| `android.permission.CAMERA` | Yes (Runtime) | Required only when the user opens the live QR camera scanner (`android.hardware.camera` marked `required="false"`). Users who deny camera permission can still generate QRs, use Bulk Studio, and scan gallery images via Photo Picker. |
| `android.permission.INTERNET` | Yes | Sign-in, cloud backup, Product Finder and Google Sheets features. Core QR features do not need it. |
| `android.permission.ACCESS_NETWORK_STATE` | Yes | Detect connectivity before online features run. |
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

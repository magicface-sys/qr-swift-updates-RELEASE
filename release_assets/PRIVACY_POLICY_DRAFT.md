# Privacy Policy — QR Swift (Draft)

> **Draft for the developer to review before publishing.** Replace the bracketed placeholders, host this page at a public URL, and have it checked against the final build and applicable law (for example India's DPDP Act and GDPR if you serve those users). This is not legal advice.

**Effective Date:** `[DEVELOPER_EFFECTIVE_DATE]`
**Developer:** MUNESH
**Contact Email:** `[DEVELOPER_CONTACT_EMAIL]`

---

## 1. Overview

QR Swift is a QR code generator, scanner and bulk-export tool for Android. Its core features work entirely on your device. A few optional features connect to online services. They run only if you choose to use them, and this policy explains what each one sends.

## 2. What stays on your device

- **Scan and generation history** is stored in a private local database. You can delete single items or clear everything in the app, or remove it by uninstalling.
- **Exports** (PNG, ZIP, PDF) are created locally and saved or shared only when you choose.
- **Camera** frames are processed in memory to read QR codes and are never recorded or uploaded.
- **Photos and files** are accessed only through the Android Photo Picker and file picker, for the specific items you select.
- **Link safety checks** on scanned URLs run offline on your device.

## 3. Optional features that use the internet

### Sign-in with Google (Firebase Authentication)
Some features (Product Finder, Import/Export, theme customization) require signing in with Google. If you sign in, we receive your name, email address, profile photo and a unique user ID from your Google account. Your name, email, photo link and theme preferences are stored in Google Firebase (Firestore) so your profile and appearance settings follow you across devices. Your scan history is **not** uploaded; it stays on your device.

You can delete your account in the app. This deletes your profile document and your Firebase sign-in account. `[DEVELOPER: confirm no other cloud data exists before publishing]`

### Product Finder
If you use Product Finder, the barcode or product text you enter, or a reduced-size image you choose to analyse, is sent to Google's AI service (via Firebase AI Logic) and to public product-catalog websites to identify the product. Images are sent only after you give explicit consent in the app.

### Google Sheets import / export
If you connect Google Sheets, QR Swift requests access to your spreadsheets in your own Google account to create or update the sheet you choose. Data goes directly between your device and Google.

### Advertising (Google AdMob)
QR Swift shows ads served by Google AdMob: a rewarded video before bulk QR generation and occasional full-screen ads. AdMob may collect device identifiers (such as the advertising ID), IP address and ad interaction data to serve and measure ads, as described in Google's privacy policy. The content of the QR codes you scan or create is never shared with advertisers. Where required (EEA/UK) we ask for your consent first, and you can change your choice any time under Settings > Privacy > Ad privacy options.

### New-version check
Unless you turn off "New app versions" in Notification settings, QR Swift asks GitHub (api.github.com) about once a day whether a newer official release exists. The request contains no account, device or scan data. As with any web request, GitHub can see your IP address. You can switch this off at any time in the app.

## 4. Services we rely on

Firebase (Authentication, Firestore, App Check, AI Logic) and Google Play services, provided by Google, and GitHub for the optional new-version check. They process data under Google's own privacy policy. App Check helps verify that requests come from the genuine app.

## 5. What we do not do

We do not sell your data, show ads, or use third-party advertising or analytics SDKs.

## 6. Links in QR codes

QR Swift never opens a link automatically. If you tap "Open Link" and confirm, your browser opens the URL independently of QR Swift.

## 7. Retention and deletion

Local data is kept until you delete it or uninstall the app. Your cloud profile is kept until you delete your account in the app.

## 8. Children's privacy

QR Swift is not directed at children under 13, and we do not knowingly collect their personal information.

## 9. Changes to this policy

Updates will be posted at `[DEVELOPER_PRIVACY_POLICY_URL]` with a new effective date.

## 10. Contact

For privacy questions, contact MUNESH at `[DEVELOPER_CONTACT_EMAIL]`.

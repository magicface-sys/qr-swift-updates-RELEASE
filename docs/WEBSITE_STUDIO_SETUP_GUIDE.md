# QR Swift – AI Website Studio Setup & Architecture Guide

## 1. Architecture Overview

QR Swift – AI Website Studio extends the existing native Kotlin + Jetpack Compose + MVVM QR Swift Android application without replacing or removing any existing QR Generator, Scanner, Bulk QR, History, Import/Export, Google Sheets, Product Finder, or Theme modules.

| Layer | Module / File | Purpose |
| :--- | :--- | :--- |
| **Domain Models & Templates** | `domain/website/WebsiteModels.kt`, `WebsiteTemplateCatalog.kt` | JSON-serializable multi-page website schema, 21 professional starter templates, 15 section types, SEO metadata, custom domain config, version history |
| **Static Site Compiler & SEO Audit** | `domain/website/WebsiteHtmlCompiler.kt` | Compiles structured websites into responsive HTML5/CSS3/JS, `sitemap.xml`, `robots.txt`, `404.html`, JSON-LD, Open Graph, ZIP export, and deterministic SEO/Accessibility/Performance scoring |
| **AI Website Engine** | `domain/website/AiWebsiteEngine.kt` | Real Firebase AI Logic (`Firebase.ai`) generator & context-preserving AI editor assistant with structured JSON output and automatic model failover |
| **Local & Cloud Persistence** | `data/local/WebsiteDraftEntity.kt`, `WebsiteDraftDao.kt`, `AppDatabase.kt`, `data/website/WebsiteCloudRepository.kt` | Offline-first Room v3 drafts (Guest Mode & offline edits) + owner-isolated Firestore sync (`/users/{userId}/websites/{siteId}`) + non-destructive Guest-to-Account migration |
| **Encrypted Token Vault** | `data/website/WebsiteCredentialVault.kt` | Device-local Android Keystore AES-256-GCM encryption for user-supplied hosting API tokens (never uploaded to Firestore) |
| **Free Hosting & ZIP Export** | `data/website/HostingProviderAdapters.kt` | Real official HTTPS API adapters for Cloudflare Pages, GitHub Pages, Netlify, and Vercel + custom domain DNS setup + FileProvider ZIP export + real analytics fetcher |
| **UI & Visual Editor** | `ui/website/WebsiteStudioViewModel.kt`, `WebsiteStudioScreen.kt`, `WebsiteEditorScreen.kt`, `WebsiteEditorSubPanels.kt` | Studio Hub (AI Builder, 21 Templates, My Sites Dashboard), Visual Section Editor, Mobile/Tablet/Desktop sandboxed WebView Preview, AI Chat Assistant, Publish & QR handoff, SEO & Stats |

---

## 2. Access Modes & Guest-to-Account Migration

- **Guest Mode (No Login Required):**
  - Up to 5 AI website builds/edits and 3 local Room drafts.
  - Full access to all 21 templates, visual editor, Photo Picker image uploads, responsive preview, static ZIP export, and single Website QR code creation.
- **Registered Account Mode (Google Sign-In via Credential Manager + Firebase Auth):**
  - Unlimited AI builds/edits, cloud sync to Firestore `/users/{userId}/websites/{siteId}`, cross-device restore, and Bulk Page QR creation.
  - **Guest-to-Account Migration:** When a guest signs in with local drafts on device, an explicit **Import Guest Website(s)** card appears in Website Studio. Importing deduplicates by project ID, syncs drafts to Firestore, and never silently deletes local copies.

---

## 3. Free Static Hosting Provider Configuration

Users connect their own free-tier hosting token inside **Editor → Publish & QR → Connect Token**. Tokens are encrypted locally via Android Keystore AES-256-GCM.

1. **Cloudflare Pages (Recommended Free Tier)**
   - Create an API token at `https://dash.cloudflare.com/profile/api-tokens` with **Account → Cloudflare Pages → Edit** permission.
   - Enter your **API Token** and **Cloudflare Account ID** in the app.
   - Free tier: 500 builds/month, unlimited static bandwidth, automatic SSL & custom domains.
2. **GitHub Pages**
   - Create a Personal Access Token (`repo` scope) at `https://github.com/settings/tokens`.
   - Enter your **API Token**, **GitHub Username**, and optional **Repository Name**.
3. **Netlify**
   - Create a Personal Access Token at `https://app.netlify.com/user/applications`.
   - Enter your **API Token** (and optional existing Site ID).
4. **Vercel**
   - Create a token at `https://vercel.com/account/tokens`.
   - Enter your **API Token** to deploy directly to Vercel's static edge network.

---

## 4. Optional Cloudflare Worker (Privacy-First Analytics & Branded Subdomains)

Deploy `/cloudflare-worker/website-studio-worker.js` using Wrangler:

```bash
npx wrangler kv namespace create ANALYTICS_KV
npx wrangler deploy cloudflare-worker/website-studio-worker.js
```

Paste your deployed Worker HTTPS URL (e.g. `https://qrswift-analytics.your-subdomain.workers.dev`) into **Publish & QR → Privacy-First Analytics Worker URL**, then refresh **SEO & Stats** to view real visitor counts, page views, and QR code scan visits (`?utm_source=qrswift_qr`).

---

## 5. Security & Compliance Highlights

- **No Hardcoded API Keys:** Gemini AI runs exclusively through Firebase AI Logic + Firebase App Check.
- **Strict XSS & Code Sandboxing:** All user copy is HTML-escaped; URLs are validated against safe schemes; `CUSTOM_HTML` blocks render strictly inside `<iframe sandbox="allow-scripts">` and preview WebViews disable file/content access.
- **Zero Broad Storage Permissions:** Visual editor photo uploads use Android's zero-permission `ActivityResultContracts.PickVisualMedia` with MIME validation (`image/jpeg`, `image/png`, `image/webp`) and automatic compression.
- **Zero-Trust Firestore Rules:** `/users/{userId}/websites/{siteId}` enforces strict owner-only CRUD, exact schema validation, immutable `userId`/`siteId`/`createdAt`, and document size limits.

---

## 6. Local Verification Commands

```bash
# Run Firestore security rules unit tests (requires Firestore emulator on 127.0.0.1:8085)
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js

# Run Android unit & Robolectric Compose UI tests
./gradlew :app:testDebugUnitTest
```

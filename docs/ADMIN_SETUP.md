# Switz Admin App: Setup Guide

This guide is for the owner (one person, no backend experience needed). Follow the steps in order.

## A. What the system is

```
 Admin app (your phone)  --Google sign-in-->  Firebase Auth
        |                                          |
        | 1) writes settings directly              | ID token
        v                                          v
 Firestore appConfig/global            Cloudflare Worker "admin API"
        |                              (holds the secrets; checks your token + uid)
        | read live                        |                 |
        v                                  v                 v
   Switz app (users)                 FCM push (topic     GitHub Releases
                                      switz-all)         (list / publish)
                                           |                 |
                                           v                 v
                                       Switz app         Switz daily update check
```

- **Settings path:** maintenance switch, force update, feature flags go straight to Firestore (`appConfig/global`). Firestore rules only allow admins to write.
- **Worker path:** push notifications and publishing releases go through a small Cloudflare Worker, because those need secrets. No secret is ever inside either APK.
- **Who is an admin:** a Firestore document `admins/<your-uid>` that you create by hand. Apps can never create it.

## B. Firebase console

1. Firebase console > Project settings > Your apps > **Add app > Android**. Package name: `com.aistudio.switzadmin`.
2. Add your **SHA-1** (debug build: run `cd admin-app && ./gradlew signingReport` and copy the SHA-1 of the `debug` variant; for a release keystore use `keytool -list -v -keystore <file>`).
3. Download `google-services.json` and put it in `admin-app/` (it is git-ignored; do not commit it).
4. Authentication > Sign-in method > enable **Google**.
5. Sign in once with the admin app. Then find your uid: Authentication > Users > copy the **User UID** of your account.
6. Firestore Database > select the named database used by Switz (id is in `app/src/main/res/values/firebase_applet_config.xml`, `firestore_database_id`) > Start collection `admins` > Document ID = your uid > add any one field, e.g. `note` (string) = `owner`.
7. Publish the rules from the repo root:
   ```
   firebase deploy --only firestore:rules
   ```
   Your Google account must have a verified email (Google accounts do).

## C. Push notifications (FCM service account)

1. Google Cloud console (same project) > APIs & Services > Library > enable **Firebase Cloud Messaging API** (HTTP v1).
2. IAM & Admin > Service accounts > create one (e.g. `switz-fcm-sender`) with the role **Firebase Cloud Messaging API Admin**. (Alternatively use the default "Firebase Admin SDK" service account.)
3. Keys > Add key > Create new key > JSON. Keep this file private; you will paste its content as a Worker secret in step E, then delete the downloaded file.

## D. GitHub token

GitHub > Settings > Developer settings > Personal access tokens > **Fine-grained tokens** > Generate:
- Repository access: **Only select repositories** > this repo.
- Permissions: **Contents: Read and write** (nothing else).
- Set an expiry and note it in your calendar.

## E. Deploy the worker

```
cd cloudflare-worker
cp wrangler.admin.toml.example wrangler.admin.toml     # edit the [vars] values
npx wrangler login
npx wrangler secret put FCM_SERVICE_ACCOUNT_JSON -c wrangler.admin.toml   # paste the full JSON, Enter
npx wrangler secret put GITHUB_TOKEN -c wrangler.admin.toml               # paste the PAT
npx wrangler deploy -c wrangler.admin.toml
```
Vars to set in the toml: `FIREBASE_PROJECT_ID`, `ADMIN_UIDS` (your uid, comma separated for more), `GITHUB_REPO`, `FCM_TOPIC` (`switz-all`). Do not commit `wrangler.admin.toml` with real values.
Check it works: open `https://<your-worker>.workers.dev/health`; it must show `{"ok":true}`.
Run the worker tests any time: `cd cloudflare-worker && npm test` (Node 18+).

## F. Point the admin app at the worker

Add this line to `~/.gradle/gradle.properties` (or `admin-app/local.properties`):
```
adminApiBaseUrl=https://<your-worker>.workers.dev
```
The admin app reads it as `BuildConfig.ADMIN_API_BASE_URL`. No trailing slash.

## G. App Check

If App Check **enforcement** is on for Firestore, the admin app must be registered too: Firebase console > App Check > Apps > admin app > Play Integrity (for Play-distributed builds) or add a **debug token** for sideloaded/debug builds. Otherwise Firestore calls from the admin app (and Switz reading `appConfig`) are rejected.

## H. Build the admin APK

```
cd admin-app && ./gradlew assembleDebug
```
The APK is in `admin-app/app/build/outputs/apk/debug/`. Install it on your phone and sign in with the admin Google account.

## I. What each admin screen does for users

| Admin screen | What users see |
|---|---|
| Maintenance switch + message | Switz shows a maintenance screen with your message |
| Force update (min version code, message, update URL) | Installed versions below the minimum are asked to update (link to your GitHub release) |
| Feature flags (productFinder, websiteStudio, googleSheets, bulkStudio, containerGenerator) | Disabled features are hidden or blocked in Switz |
| Push | A notification (announcement / update / tip) to everyone subscribed to `switz-all` |
| Updates tab | Lists recent GitHub releases; publishes a draft |
| Audit log | Your own history of admin actions (`adminAudit`) |

## J. Release flow

1. Push a tag: `git tag vX.Y.Z && git push origin vX.Y.Z`.
2. `release.yml` builds the app and creates a **DRAFT** release.
3. Open the admin app > Updates tab > check the draft > **Publish**.
4. Optionally send a push of kind UPDATE and/or raise `minVersionCode`.
5. Users' daily update check sees the new release.

## K. Security notes

- `appConfig/global` is readable by anyone by design (the app must read it before sign-in). **Never put secrets there.**
- Revoke an admin: delete their `admins/<uid>` doc (and remove the uid from `ADMIN_UIDS`, then redeploy).
- Rotate the GitHub PAT and the service-account key regularly: create a new one, run `wrangler secret put` again, delete the old one.
- The Worker only accepts valid Firebase ID tokens of allow-listed uids with a verified email, rejects bodies over 4 KB and never logs tokens.
- Push links and update URLs are restricted to `https://github.com/magicface-sys/`.

## L. Honest limitations

- FCM topic push is **best effort**: delivery is not guaranteed or instant.
- Data messages are **not delivered to force-stopped apps** (Android rule) until the user opens the app again.
- The daily GitHub poll in Switz still exists as a fallback for updates.
- Switz reads `appConfig` fail-open: if the doc or network is unavailable, there is no restriction (so a kill switch cannot reach offline users).
- Firestore rules tests (`firestore.test.js`) need the Firestore emulator (Java 25+ with current firebase-tools): `firebase emulators:exec --only firestore "node --test firestore.test.js"`.

## M. Web dashboard (users, devices, logs, insights, learning queue)

A static page in `admin-web/` for a browser. It reads what users **opted in** to share and lets you approve product links.

**What users share (only after they switch it on in Smart Detectors > Learning and privacy):**
- Switch 1, usage insights: Google name and e-mail, phone name and model, Android and app version, and log lines (type of action, detector, found / not found, text / photo / share). Never photos, search text or barcodes. Switching it off deletes it, and so does deleting the account.
- Switch 2, help improve results: the text of matches the user confirmed (for example "red root veg" meant SKU 10000047). Nothing reaches other users until you approve it here.

**Setup**
1. Publish the rules: `firebase deploy --only firestore:rules` (adds `insightProfiles`, `insightEvents`, `mappingSubmissions`, `approvedMappings`).
2. Firebase console > Project settings > Your apps > **Add app > Web**. Copy `apiKey` and `appId` into `admin-web/config.js` (they are public settings, not secrets).
3. Authentication > Settings > **Authorized domains**: add the domain where you host the page.
4. Host the folder. Cloudflare Pages is the simplest: `npx wrangler pages deploy admin-web --project-name switz-admin`. Firebase Hosting or any static host also works.
5. Open the page and sign in with the Google account whose uid is in `admins/<uid>` (section B step 6). Anyone else is refused, and the Firestore rules refuse them too.

**Tabs:** Overview (users, activity, not-found rate, errors, versions, devices, per-day chart), Users (searchable, CSV export, click a user for their logs), Logs (filters, CSV export), Learning queue (approve or reject grouped suggestions, revoke approved links). Approvals are written to `adminAudit`.

**Limits to know:** the dashboard loads the newest 1000 profiles and 2000 log lines and computes the charts in the browser. Revoking a link stops new downloads; phones that already have it keep it. Log lines are not deleted automatically; delete old ones in the console or ask for a retention job.

### M.2 Platforms tab (Flipkart / BigBasket / Zepto / Blinkit / Other)

On every product the person can mark where it is sold. For "Other" the app asks for the company name. The choice is
kept on the phone; it is sent to the `platformReports` collection (one document per user and product) only when the
person has switched on "contribute" in the privacy card. The Platforms tab shows counts, the company names typed
under "Other" (grouped ignoring case) and a CSV export. Redeploy the rules (`firebase deploy --only firestore:rules`)
for this collection. Turning sharing off or deleting the account removes the person's `platformReports`.

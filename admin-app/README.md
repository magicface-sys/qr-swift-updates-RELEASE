# Switz Admin (Android)

Private admin app for the Switz user app. It is a **standalone Gradle project** (not part of the
root build). Sign in with Google; only accounts that have a Firestore doc `admins/{uid}` get in.

Tabs: **Push** (send a notification to all users), **Updates** (publish GitHub draft releases,
announce / force an update), **Control** (maintenance switch and feature flags), **Log**
(last 50 admin actions).

## Build

```bash
cd admin-app
./gradlew assembleDebug        # APK: app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # pure-Kotlin validator / parser tests
```

Only the debug build is documented; there is no release signing config on purpose.

## You need two things

1. `app/google-services.json` downloaded from the Firebase console for Android package
   `com.aistudio.switzadmin` (add the debug SHA-1 so Google sign-in works). It is git-ignored.
   Without it the app builds, but sign-in shows a setup error.
2. `adminApiBaseUrl`: the Cloudflare Worker URL. Put `adminApiBaseUrl=https://your-worker.example`
   in `admin-app/local.properties` (git-ignored) or pass `-PadminApiBaseUrl=...`. Without it Push
   and Releases show a clear "not configured" message.

Debug builds use the Firebase App Check debug provider: register the token printed in logcat in
the Firebase console if App Check is enforced.

Full setup guide (Firebase, creating `admins/{uid}`, worker deploy): [`docs/ADMIN_SETUP.md`](../docs/ADMIN_SETUP.md).

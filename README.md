# Cadence — Subscription & Renewal Tracker

Cadence is a local-first Android application built with Kotlin, Jetpack Compose, and Material 3 for tracking recurring subscriptions, free trials, renewal schedules, and multi-currency spending—with optional Google Drive AppData sync and on-device PIN & biometric app lock.

## Features

- **Dashboard & Spending Summary:** Track normalized monthly spending, projected yearly totals, remaining obligations for the current month, and upcoming renewals due soon.
- **Renewal Calendar:** Interactive monthly calendar highlighting billing dates, free-trial expirations, and daily/monthly totals.
- **Spending Insights:** Category breakdown donut chart, 6-month commitment forecast, billing-cycle breakdown, and top subscriptions ranking.
- **Multi-Currency Support:** Assign any of 150+ currencies (including USD, EUR, RUB, GBP, and custom validated ISO codes) per subscription, with automatic conversion into your main currency using cached live daily exchange rates.
- **Smart Service Discovery:** Choose from a built-in catalog of popular services or look up any service name or website URL online to prefill its logo, website link, category, and typical plans.
- **11-Category Taxonomy:** Organize recurring expenses across SaaS, Media & Creator Access, Education, Health & Wellness, Food & Beverage, Home & Property, Mobility & Leasing, Telecoms & Utilities, Commerce Perks, Professional & B2B, Culture & Venues, and Other.
- **Renewal & Free-Trial Alerts:** Background `WorkManager` reminders before upcoming charges and trial conversions.
- **Local-First Storage & Backup:** Offline-first Room SQLite database (structured with an income-ready cashflow schema) with optional Google Drive AppData sync and portable JSON export/import.
- **PIN & Biometric App Lock:** Optional 4-digit PIN lock (salted PBKDF2-HMAC-SHA256 hash stored strictly on-device), fingerprint/face unlock via `BiometricPrompt`, failed-attempt lockout cooldown, and screenshot protection (`FLAG_SECURE`).
- **Adaptive UI:** Sleek dark finance theme with light & system theme modes, edge-to-edge layout, and responsive `NavigationBar` / `NavigationRail` support.

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material Design 3, Navigation Compose
- **Architecture:** MVVM with `StateFlow` / `ViewModel` and Constructor Injection
- **Local Persistence:** Room SQLite (`version 2`) + Jetpack DataStore
- **Background Work:** AndroidX WorkManager
- **Security:** AndroidX Biometric (`BiometricPrompt`) + PBKDF2-HMAC-SHA256 PIN verification
- **Networking & Images:** OkHttp, Coil, Google Drive AppData API
- **Online Lookup:** Firebase AI Logic (App Check) with live website metadata fallback

## Building Locally (Android Studio)

- **Requirements:** Android Studio (latest stable), JDK 11+, Android SDK 36 (`minSdk = 24`, `targetSdk = 36`).
- **Firebase Configuration (Optional for AI Lookup):**
  1. Create or open a Firebase project and register an Android app with `applicationId = "com.aistudio.cadence.kqvxrm"` (or your own package ID).
  2. Download `google-services.json` and place it at `app/google-services.json`.
  3. Enable Firebase AI Logic and Firebase App Check in the Firebase Console if you want AI-assisted service lookup.
- **Signing:** A standard Android debug keystore (`debug.keystore`) is used for debug builds. Release signing reads `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` from environment variables.
- **Run:**
  ```bash
  ./gradlew :app:assembleDebug
  ```

## GitHub Actions CI & Release Builder

The workflow in `.github/workflows/android-build.yml` automatically:

- **Incremental Versioning:** Sets `versionCode` to `${{ github.run_number }}` on every run so each build increments monotonically (allowing clean in-place APK upgrades on Android devices and Google Play compatibility). `versionName` uses the git tag (e.g., `v1.2.0` → `1.2.0`), an optional manual `version_name` input, or `1.0.<run_number>`.
- **Signed Release Builds by Default (APK + AAB):** Triggered on every push to `main`, `v*` version tags (e.g., `git tag v1.0.0 && git push origin v1.0.0`), and manual **Actions → Run workflow** (`release` is selected by default). Runs unit tests (`testDebugUnitTest`), produces both a signed `.apk` (for direct in-place install) and `.aab` (Play Store bundle) with SHA-256 checksums, and automatically publishes GitHub Releases on `v*` tags.
- **Debug Builds:** Runs on pull requests (where release signing secrets aren't exposed) or when `debug` is explicitly selected via manual **Run workflow**.

### Setting Up Your Android Release Keystore & GitHub Secrets

1. **Generate a persistent release keystore locally** (keep `my-upload-key.jks` backed up safely—never commit it):
   ```bash
   keytool -genkeypair -v \
     -keystore my-upload-key.jks \
     -keyalg RSA -keysize 2048 -validity 10000 \
     -alias upload
   ```
   *(The alias **must** be `upload` to match `app/build.gradle.kts`.)*

2. **Base64-encode the keystore for GitHub Secrets:**
   - **macOS / Linux:**
     ```bash
     base64 -i my-upload-key.jks | tr -d '\n'
     ```
   - **Windows (PowerShell):**
     ```powershell
     [Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks"))
     ```

3. **Add secrets in GitHub** under **Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Required for | Description |
| --- | --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Release builds | Base64 output from step 2 (`my-upload-key.jks`, alias `upload`) |
| `RELEASE_STORE_PASSWORD` | Release builds | Keystore password you entered in `keytool` |
| `RELEASE_KEY_PASSWORD` | Release builds | Key password you entered in `keytool` |
| `DEBUG_KEYSTORE_BASE64` | Optional (consistent debug upgrades) | Base64-encoded `debug.keystore` (if omitted, CI generates an ephemeral debug keystore) |
| `GOOGLE_SERVICES_JSON_BASE64` | Optional (Firebase AI Logic) | Base64-encoded `app/google-services.json` |
| `RECAPTCHA_SITE_KEY` | Optional (Firebase App Check) | reCAPTCHA Enterprise site key for App Check |

*(Tip: If you use Firebase or Google Drive Sync with signed release APKs, register your release keystore's SHA-1 fingerprint—printed via `keytool -list -v -keystore my-upload-key.jks -alias upload`—in Firebase Console & Google Cloud OAuth credentials.)*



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

- Runs unit tests (`testDebugUnitTest`) and builds a downloadable **Debug APK** on every push or pull request to `main` (and via the manual **Run workflow** button in the Actions tab).
- Builds a signed **Release APK + Play Store AAB** (and publishes a GitHub Release on `v*` version tags such as `v1.0.0`).

### Optional GitHub Repository Secrets (`Settings → Secrets and variables → Actions`)

| Secret | Required for | Description |
| --- | --- | --- |
| `GOOGLE_SERVICES_JSON_BASE64` | Optional (Firebase AI Logic) | Base64-encoded contents of your `app/google-services.json` |
| `RECAPTCHA_SITE_KEY` | Optional (Firebase App Check) | reCAPTCHA Enterprise site key for App Check |
| `DEBUG_KEYSTORE_BASE64` | Optional (Consistent Debug SHA-1) | Base64-encoded `debug.keystore` (if omitted, CI generates a fresh debug keystore automatically) |
| `RELEASE_KEYSTORE_BASE64` | Release builds only | Base64-encoded upload keystore (`.jks`, key alias `upload`) |
| `RELEASE_STORE_PASSWORD` | Release builds only | Keystore password |
| `RELEASE_KEY_PASSWORD` | Release builds only | Key password |


# ILMORA TECHNOLOGIES — Home Delivery & Commerce Platform

Official production platform for **AASANI** (**Life Made Easier.** — Makli delivery operations, developed by **ILMORA Technologies**), combining a native **Android Kotlin + Jetpack Compose** host application, a self-contained bilingual **Web/PWA Application** (`index.html`), and a **Node.js HTTPS Backend** for Admin authentication, cross-device customer shopping-list sync, GitHub Control Center operations, and APK release publishing.

- **Official Repository**: `https://github.com/howiearn53-cyber/ILMORA-Technology-s`
- **Android Application ID (`packageName`)**: `com.aistudio.ilmora.kxmpzq` (Kotlin namespace: `com.example`)

---

## Version Summary (Web App vs. Android APK)

| Component | Version Identifier | Source of Truth | Notes |
| --- | --- | --- | --- |
| **Web / PWA Application** | `1.9.0` | `web-dist/index.html`, `app/src/main/assets/index.html` | Single-file HTML/JS storefront, Rider portal, and Admin Command Center (`aasani-v1.9.0-b10`) |
| **Android APK (`versionName`)** | `1.9.0` | `app/build.gradle.kts`, `version-manifest.json`, `APK/version.json`, `ILMORA/Release/release.json` | Human-readable release version shipped in the Android package |
| **Android APK (`versionCode`)** | `10` | `app/build.gradle.kts` (`versionCode = 10`) | Monotonic integer build number enforced for safe in-app upgrades |

> Always increment `versionCode` in `app/build.gradle.kts` on every Android APK release; Web App UI/assets (`web-dist/index.html`) can be deployed independently or bundled inside the next APK build.

---

## Implemented Architecture & Features

### 1. Customer Application (Android & Web)
- **Light Mode Emerald & Amber Bilingual Storefront**: High-contrast Light Mode design tokens (`#F8FAF8` ivory, `#FFFFFF` cards, `#0F5132` emerald, `#B45309` amber), Admin-configured dynamic Home Banner (`store.homeBanner`), device-aware performance tiers (`DeviceOptimizationHelper.kt` -> `performance` / `balanced` / `high_quality`), Quick View product modal, live Search autocomplete, 12/page catalog pagination, Favorites, Public Reviews, Cart, and instant English LTR / Urdu RTL switching.
- **Zero-Auth Household Local Profiles & Privacy-First Catalog**: Automatic active local Customer Profile (`ILM-10001+`) with seamless local multi-profile switching (zero login, password, or OTP prompts), zero numeric stock exposure to customers (`Available`, `Limited Stock`, `Out of Stock` only), Makli-only FREE Delivery (`Rs. 0`) Cash-on-Delivery (COD) checkout with fresh GPS coordinates (`LocationHelper.kt`) and Address Book, 4-stage order progress timeline, and Personal Customer COD & Account Ledger.
- **Redesigned 3-Option Customer Menu (`⋮`)**:
  1. **Smart Shop Assistant**: Powered by Firebase AI Logic (`SmartShopAssistantEngine.kt`, Gemini model) with Firebase App Check (`AppCheckInit.kt`), providing English and Urdu natural-language product search, complementary live-catalog recommendations, real prices/availability status, and direct `+ Cart` and `+ List` actions.
  2. **Family Shopping List**: Customer-isolated multi-list manager with inline item editing, `Pending` / `Purchased` filters, progress indicator, pending and total cost estimates, bulk pending-to-cart add, out-of-stock indicators, and HTTPS cross-device sync (`CustomerListSyncClient.kt` -> `POST /api/customer/shopping-lists/sync`).
  3. **App Update**: Dedicated update screen showing installed vs. latest APK `versionName` and `versionCode`, verified SHA-256 checksum preview, live download percentage bar, cancel/retry controls, `REQUEST_INSTALL_PACKAGES` permission prompt, and verified `FileProvider` handoff (`UpdateManager.kt`), backed by automatic 6-hour background checks and launch/resume checks.

### 2. Rider Delivery & Settlement Portal
- Role-gated Staff Sign-In (opened by tapping the ILMORA brand logo 5 times).
- Confirmed / Active / Completed delivery queue filters, route optimization and Google Maps navigation handoff (`openExternalNavigation`), COD collection verification with discrepancy detection, cash/digital settlement submission with Android Photo Picker receipt attachment (`MediaCaptureHelper.kt`), and foreground duty GPS tracking (`RiderTrackingService.kt`).

### 3. Admin Command Center
- **Fixed Admin Account & Device-Local Android Keystore Authentication**: Admin username is fixed to `admin` (read-only) and runs **100% locally on the device** with zero external server, Firebase, OTP, or GitHub dependency (`LocalAdminAuthManager.kt`). On first setup, a cryptographically strong 16-character random password (uppercase, lowercase, numbers, special characters) is generated via `SecureRandom`, displayed clearly with **Copy** and **Show/Hide** controls, and requires explicit confirmation before saving as a salted `PBKDF2WithHmacSHA256` hash (`120,000` iterations) inside **Android Keystore AES-256-GCM** encrypted storage. Stored credentials persist across APK updates and migrations.
- **Optional Password Management & Role Separation**: **Admin Settings → Security → Change Admin Password** lets the Admin rotate passwords anytime (`Current Password`, `New Password`, `Confirm New Password`), immediately invalidating the old password and older session tokens without touching Rider credentials.
- **Device-Local Limitation**: Admin authentication and password changes are strictly device-local and do **not** automatically sync across multiple devices.
- **Operational & BI Suites**: Executive / Operations / Analytics workspace modes, memoized analytics engine (`computeReports()`), deterministic Smart Business Insights (`computeSmartBusinessInsights()`), interactive Drill-Down Modal (`renderAdminDrilldownModal()`), customizable Smart Report Canvas (`pinnedReports`), 20/page table pagination, Dynamic Home Banner & Typography controls, Global Search, Notification Center, Order Dispatch, Customer Directory & Feedback moderation, Product/Inventory/Warehouse transfers, Rider Accounts & Live Map, Audit Trail, and JSON Backup & Restore.
- **Financial Ledger & Accounting**: Double-entry Chart of Accounts, 9 operating expense categories, supplier purchases, opening balances, COD discrepancy review, rider cash/digital settlements, daily closing, journal reversals, and 15 CSV-exportable financial reports.
- **Technology Center**: Public GitHub Control Center (`GitHubControlClient.kt`), App Update Management with automatic 6-hour & launch/resume checks toggle, stable release pinning (`APK/version.json` with `"rollback": true`), and optional HTTPS backend integration for controlled file commits and APK release publishing.

---

## Security & Credential Policy

1. **No Hardcoded Admin Passwords or Secrets**:
   - No Admin password, `GITHUB_TOKEN`, or `ILMORA_ADMIN_SECRET` is stored in `index.html`, `web-dist/`, Kotlin source files, `strings.xml`, `AndroidManifest.xml`, or repository documentation.
2. **Local Keystore Admin Storage & Backend-Only Publishing Secrets**:
   - Local Admin authentication stores only salted `PBKDF2WithHmacSHA256` hashes encrypted with Android Keystore AES-256-GCM (`ilmora_local_admin_auth_v1`) — never plaintext passwords.
   - `GITHUB_TOKEN` and `ILMORA_ADMIN_SECRET` live strictly in backend environment variables (`.env` on your deployed server or cloud Secret Manager) for optional GitHub release publishing.
   - Active Admin session tokens (`ui.adminAuthToken`) and backend secrets (`ui.adminBackendSecret`) remain in volatile session memory only and are wiped immediately on logout.
3. **Critical File Protection & Least Privilege**:
   - Remote GitHub commits via the backend explicitly block protected paths (`.git/**`, `*.jks`, `*.keystore`, `debug.keystore`, `.env*`, `local.properties`, `google-services.json`, `signingConfigs`).
   - Android uses zero-permission Photo Picker media selection (`PickVisualMedia`) and requests only permissions required for delivery GPS, foreground rider tracking, notifications, and verified APK installation (`usesCleartextTraffic="false"`).

---

## Backend Deployment & HTTPS Configuration (`/backend`)

The `/backend` directory is a zero-dependency Node.js HTTP server (`backend/server.js`) intended to run behind an **HTTPS reverse proxy or managed TLS platform** (Google Cloud Run, Render, Railway, Fly.io, or Nginx with Let's Encrypt).

### 1. Required Backend Environment Variables

Copy `backend/.env.example` to `backend/.env` (never commit `.env`) or configure these in your cloud host's Secret Manager:

| Variable | Required | Purpose |
| --- | --- | --- |
| `PORT` | Optional | Listening port (defaults to `8787`) |
| `GITHUB_OWNER` | Yes | `howiearn53-cyber` |
| `GITHUB_REPO` | Yes | `ILMORA-Technology-s` |
| `GITHUB_DEFAULT_BRANCH` | Optional | Target branch (defaults to `main`) |
| `GITHUB_TOKEN` | Yes (for GitHub writes) | Fine-grained GitHub PAT scoped only to `howiearn53-cyber/ILMORA-Technology-s` (`Contents: Read & Write`, `Metadata: Read`, `Actions: Read`) |
| `ILMORA_ADMIN_SECRET` | Yes (for GitHub writes & recovery) | Strong random secret authorizing `/api/github/*` write/release routes and `/api/admin/auth/recover` via `X-Ilmora-Admin-Secret` |
| `ILMORA_ADMIN_PASSWORD_HASH` | Optional (if pre-seeding) | Pre-hashed `scrypt$<saltHex>$<hashHex>` Admin password for fixed username `admin`. If omitted on first boot, `/api/admin/auth/setup` allows a single one-time password setup from the Admin Sign-In screen before locking permanently. |
| `ILMORA_ADMIN_SESSION_SECRET` | Recommended | Dedicated secret used to sign Admin `Bearer` session tokens (`8h` TTL) |
| `EXPECTED_PACKAGE_ID` | Yes | `com.aistudio.ilmora.kxmpzq` |
| `EXPECTED_SIGNING_SHA256` | Recommended | `53:CB:52:3F:B1:66:E4:3B:4F:21:CA:CB:1F:26:09:A0:11:7F:3A:EA:33:07:6D:78:D8:4D:47:8F:F8:55:FF:83` |
| `UPDATE_MANIFEST_URL` | Recommended | Permanent public Cloudflare R2 manifest URL (`https://<your-r2-domain>/aasani/manifest.json`) |
| `ALLOWED_ORIGINS` | Optional | Comma-separated HTTPS origins allowed for browser CORS (empty blocks cross-origin browser calls) |

### 2. Running Locally or on a Host

```bash
cd backend
cp .env.example .env
# Populate secrets in .env (do not commit .env)
npm start
```

Deploy `/backend` behind **HTTPS**, then configure `ILMORA_BACKEND_BASE_URL` in your AI Studio Secrets / `.env` at build time so Admin authentication connects automatically without requiring manual URL entry on sign-in.

---

## GitHub Releases, Cloudflare R2 & Android APK Update Configuration

### Release Pipeline (`.github/workflows/ilmora-release.yml`) & Local Helper (`scripts/prepare-release.sh`)
- Repository `howiearn53-cyber/ILMORA-Technology-s` stays **Private**; customer updates are served via public **Cloudflare R2** (`releases/<versionName>/AASANI.apk` immutable + `aasani/manifest.json` updated atomically last).
- Validates `applicationId == com.aistudio.ilmora.kxmpzq`, semver `versionName`, strictly increasing `versionCode`, approved keystore certificate SHA-256 (`53:CB:52:3F:...`, never ephemeral keystores), and runs `:app:testDebugUnitTest`.
- Signs `:app:assembleRelease` directly with the approved keystore, verifies signatures with `apksigner` & `aapt2`, pauses at **`ilmora-production`** for Admin approval, uploads the immutable APK to R2, verifies its public HTTPS SHA-256, creates a private GitHub Release archive, and finally updates `aasani/manifest.json`.

### Required GitHub Actions Secrets (Repo Settings -> Secrets and variables -> Actions)
- `ILMORA_KEYSTORE_BASE64`: Single-line Base64 encoding of your approved signing keystore.
- `ILMORA_KEYSTORE_PASSWORD`: Keystore password.
- `ILMORA_KEY_ALIAS`: Key alias inside the keystore (`androiddebugkey` or matching production alias).
- `ILMORA_KEY_PASSWORD`: Private key password.
- `CLOUDFLARE_ACCOUNT_ID`, `CLOUDFLARE_R2_ACCESS_KEY_ID`, `CLOUDFLARE_R2_SECRET_ACCESS_KEY`, `CLOUDFLARE_R2_BUCKET`, `CLOUDFLARE_R2_PUBLIC_BASE_URL`: Cloudflare R2 credentials and public HTTPS base URL.

> Never commit `.keystore`, `.jks`, `.env`, passwords, R2 keys, or tokens to Git.

### In-App Update Verification (`UpdateManager.kt`)
- Automatic + manual update architecture: `autoUpdateEnabled` defaults to `true`, running `WorkManager` (`UpdateCheckWorker.kt`) every **6 hours** plus rate-limited foreground checks against `BuildConfig.ILMORA_UPDATE_MANIFEST_URL` (Cloudflare R2 `aasani/manifest.json`) or optional Secure Backend `/api/updates/latest`, with offline cached manifest fallback. Failed/offline update checks never block normal app usage.
- Enforces **HTTPS-only** manifest and APK URLs, `packageName == com.aistudio.ilmora.kxmpzq`, strictly higher `versionCode`, full **SHA-256** checksum match, matching **signing certificate fingerprint**, optional vs mandatory (`minimum_supported_version` lock) prompts, and `FileProvider` install handoff.

---

## Verification Commands

```bash
# Backend unit & integration tests
node --test backend/tests/server.test.js

# Android unit, Robolectric & Compose tests
gradle :app:testDebugUnitTest

# Build Android Debug APK
gradle :app:assembleDebug
```

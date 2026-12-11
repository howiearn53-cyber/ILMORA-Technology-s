# AASANI by ILMORA Technologies — Production Release Notes

## v1.9.0 (Build 10) — Repository Synchronization, Semver Update Fix & Full Build Alignment
- **Fixed `vAASANI` Version Parsing Bug (`UpdateManager.kt`, `backend/server.js`, `index.html`)**: Enforced strict semantic version extraction (`sanitizeSemverVersionName` / `UpdateController.sanitizeSemver`) so brand titles or release names like `AASANI` never leak as `New Version: vAASANI` on customer update screens or banners.
- **Official GitHub Target Synchronized to `howiearn53-cyber/ILMORA-Technology-s`**: Added canonical root `version-manifest.json`, updated `IlmoraConfigStore` (with automatic migration from legacy `ILMORA-Technology` and `ilmora-technologies` preferences), backend defaults, Web/PWA controls, `scripts/prepare-release.sh`, and documentation.
- **Unified Update UI, Offline Fallback & Full Build Sync (`1.9.0`, Build `10`)**: Unified the in-app update dialog/status card with 3-step install permission guidance and persisted manifest cache fallback, and aligned `versionName = "1.9.0"` / `versionCode = 10` across `app/build.gradle.kts`, `sw.js` (`aasani-v1.9.0-b10`), `web-dist/`, `backend/server.js`, `version-manifest.json`, `APK/version.json`, `ILMORA/Release/release.json`, and `release/update-manifest.json`.

## v1.8.0 (Build 9) — AASANI Rebrand, Soft Blue & Peach Orange Storefront & PWA Package
- **Customer-Facing Brand Redesign (AASANI — *Life Made Easier.*)**: Upgraded the customer-facing Android app, splash screen, adaptive launcher icons, and Web/PWA storefront to **AASANI** (Urdu: **آسانی**) with official attribution **Developed by ILMORA Technology** while preserving all customer IDs (`ILM-10001+`), orders (`ILM-1001+`), Makli FREE COD delivery logic, and native Kotlin integrations.
- **3D Splash Emblem & Soft Blue / Peach Orange Design System**: Extracted the official AASANI emblem (`aasani_symbol.png` / `icons/aasani-symbol.png`) for the animated 3D perspective splash screen and refreshed Material 3 + CSS tokens (`#EEF5FC` Soft Blue, `#1D63D8` Primary Blue, `#F26B21` / `#FF8A47` Peach Orange, `#FFFFFF` Pure White) alongside refined Dark Mode overrides.
- **Zero-Duplication Storefront & Bottom Drawer Detail View**: Consolidated product quick-view/detail routes into one reusable slide-up/swipe-down **`renderProductDetailDrawerHtml()`** bottom drawer (`#productDrawerSheet`), streamlined the mobile 2-column grid with near-square images and clean availability badges, and tightened visual spacing across English LTR and Urdu RTL.
- **Full PWA & Release Bundle Synchronization**: Added `manifest.webmanifest` and offline `sw.js` (`aasani-v1.8.0-b9`), unified `versionName = "1.8.0"` (`versionCode = 9`) across Android, Web, Backend, `APK/version.json`, `ILMORA/Release/release.json`, and `release/update-manifest.json`, and preserved SHA-256 + signing verification.

## v1.7.0 (Build 8) — Light Mode Emerald & Amber Redesign, Privacy-Safe Updates & Single-Source Configuration
- **High-Contrast Light Mode Identity & Zero-Duplication UI**: Upgraded native Material 3 (`#0F5132` Emerald, `#B45309` Amber, `#F8FAF8` Ivory, `#FFFFFF` cards) and web design tokens (`StatusBadge`, `ActionButton`, `SectionHeader`, `ModalSheet`, `ProductCard`, `UpdateStatusSheet`) with English LTR and Urdu RTL support across Customer, Rider, and Admin views.
- **Privacy-Clean Customer Update Experience (`UpdateController`)**: Customer update screen and banners surface clear, friendly status messages only without exposing internal URLs, raw JSON, package IDs, SHA-256 hashes, or debug errors to customers.
- **Centralized BuildConfig Backend & Safe HTML Validation**: Defined `BuildConfig.ILMORA_BACKEND_BASE_URL` as the single source of truth with Admin Settings strictly as an optional override, rejecting HTML/GitHub web URLs across `IlmoraConfigStore`, `UpdateManager`, and `GitHubControlClient`.
- **Reliable Automatic Updates & Synchronized Release Pipeline**: Unified version metadata (`1.7.0`, Build `8`), normalized APK asset matching (`ILMORA_v1.7.0.apk`), and verified SHA-256 checksums across `app/build.gradle.kts`, `APK/version.json`, `ILMORA/Release/release.json`, `ILMORA/Release/SHA256SUMS.txt`, and `backend/server.js`.
- **Device Optimization, Zero-Auth Customer Profiles & Smart BI**: Preserved `DeviceOptimizationHelper`, local household profiles (`ILM-10001+`), Makli FREE COD delivery, Android Keystore local Admin authentication, and Admin Smart BI insights.

## v1.6.0 (Build 7) — Local Admin Random Password Generator & Android Keystore Management
- **100% Local Admin Authentication (`LocalAdminAuthManager.kt`)**: Removed backend, HTTPS API URL, Firebase, OTP, and GitHub dependencies from Admin sign-in; Admin username remains fixed read-only `admin`.
- **Cryptographically Secure Initial Setup (`SecureRandom`)**: Generates a 16-character strong Admin password (uppercase, lowercase, numbers, special characters) on first setup, displays it clearly with **Copy** and **Show/Hide** controls, and requires explicit confirmation before persisting.
- **Android Keystore + Salted PBKDF2 Storage**: Stores a salted `PBKDF2WithHmacSHA256` (`120,000` iterations) hash encrypted via **Android Keystore AES-256-GCM** (`MODE_PRIVATE` SharedPreferences), persisting across app updates without plaintext storage or resets.
- **Optional Password Management & Role Isolation**: Added **Admin Settings → Security → Change Admin Password** (requiring `Current Password`, `New Password`, and `Confirm New Password`) with immediate invalidation of the old password and older sessions, while preserving Rider isolation and documenting the device-local limitation.

## v1.5.0 (Build 6) — Fixed Admin Authentication, Initial Password Setup & Authorized Recovery
- **Fixed Admin Username (`admin`)**: Standardized the single active Admin username to locked read-only `admin` with seamless migration of any legacy Admin store records without resetting existing credentials.
- **Initial Password Creation & Optional Change Password**: Added first-run Admin password setup with strength meter and confirmation, plus an optional **Admin Account → Change Password** workflow inside System Settings (`Current Password`, `New Password`, `Confirm New Password`) that immediately invalidates previous passwords and older tokens.
- **Authorized Server Recovery & Automatic Backend Connection**: Removed manual Backend URL input from Admin Login via BuildConfig/ConfigStore automatic HTTPS wiring, added rate-limited server-secret Admin password recovery (`/api/admin/auth/recover`), and enforced strict Admin vs Rider session/credential separation.

## v1.4.0 (Build 5) — Customer Menu Redesign, AI Smart Shop Assistant & Secure App Update
- **Redesigned 3-Option Customer Menu**: Streamlined the Customer Menu strictly to **Smart Shop Assistant**, **Family Shopping List**, and **App Update**, removing legacy obsolete customer menu items and routes while keeping Admin and Rider systems intact.
- **AI Smart Shop Assistant (Firebase AI Logic + App Check)**: Added natural-language product discovery in English and Urdu, complementary in-stock recommendations, clear handling of out-of-stock/unavailable requests, live catalog prices/images/stock, and direct `+ Cart` / `+ List` actions.
- **Upgraded Family Shopping List & Cross-Device Sync**: Added inline item editing, `Pending` vs `Purchased` status badges and filters, progress bar, pending/total cost estimates, out-of-stock warnings, bulk pending-to-cart add, and authenticated HTTPS cross-device sync under permanent Customer IDs (`ILM-10001+`).
- **Dedicated App Update Screen**: Consolidated ILMORA app update info, release notes, SHA-256 preview, live download percentage bar, cancel/retry buttons, install-permission prompts, and verified `FileProvider` APK installation into a single focused screen.

## v1.3.0 (Build 4) — Production Update Automation, Financial Ledger & Admin Command Center
- **Automated App Updates**: Added 12-hour `WorkManager` background update checks, network-recovery checks, single-notification-per-version alerts, and resumable/fail-closed SHA-256 & signing APK verification.
- **GitHub CI/CD & Rollback Pinning**: Added `.github/workflows/ilmora-release.yml` with `ilmora-production` Admin approval gate, `APK/version.json` canonical metadata, and non-destructive Admin release metadata pinning (`rollback: true`).
- **Complete Financial & COD Ledger**: Integrated Chart of Accounts, 9 Expense Categories, COD Verification, Rider Cash/Digital Settlements, Supplier/Purchase Ledgers, Opening Balances, Daily Closing, and CSV/Print Financial Reports.

## v1.2.0 (Build 3) — Storefront Navigation, Smart Assistant & Support Modules
- Added Three-Dot Navigation Menu, Smart Shopping Assistant, Family Shopping List, and Admin Overview/Audit Command Center.

## v1.1.0 (Build 2) — Live Rider Tracking, Route Optimization & Order Timeline
- Added Makli delivery GPS verification, 4-stage order tracking timeline, Customer Address Book, Favorites, and Verified Positive Reviews.

## v1.0.0 (Build 1) — Initial ILMORA Home Delivery Release
- Launched Customer Storefront, Account Login/Session persistence, Cart & Checkout, Rider Portal, and Admin Store Management.

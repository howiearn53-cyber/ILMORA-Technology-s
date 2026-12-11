# AASANI v1.9.0 (Build 10) Release Notes

- **Fixed `vAASANI` Version Display & Update Pipeline**: Added strict semantic version parsing (`sanitizeSemverVersionName` / `UpdateController.sanitizeSemver`) across Kotlin, Node.js backend, and Web/PWA `UpdateController` so customer update banners and App Update screens always show verified version numbers (e.g., `v1.9.0`) and never `vAASANI`.
- **Target GitHub Repository Updated (`howiearn53-cyber/ILMORA-Technology-s`)**: Added root `version-manifest.json` and aligned Android `IlmoraConfigStore` (with automatic migration from `ILMORA-Technology` and `ilmora-technologies`), `backend/server.js`, Web Admin controls, and release tooling to `https://github.com/howiearn53-cyber/ILMORA-Technology-s`.
- **Duplicate Cleanup & Full Platform Sync (`1.9.0` / Build `10`)**: Unified the customer update UX (`UpdateStatusSheet` / modal), added offline cached manifest fallback & 3-step install permission guidance, and synchronized Android APK (`AASANI_v1.9.0.apk` / `release/AASANI-latest.apk`), Web/PWA (`web-dist/`, `sw.js` `aasani-v1.9.0-b10`), and Backend (`1.9.0`) with verified SHA-256 checksums.

## Artifact Verification
- **APK File**: `AASANI_v1.9.0.apk` (mirrored as `release/AASANI-latest.apk`)
- **Package ID**: `com.aistudio.ilmora.kxmpzq`
- **Version**: `1.9.0` (`versionCode: 10`)
- **Repository**: `https://github.com/howiearn53-cyber/ILMORA-Technology-s`
- **Release Tag**: `AASANI` / `v1.9.0` (exact APK `sha256` and `apkSizeBytes` verified across `version-manifest.json`, `APK/version.json`, `ILMORA/Release/release.json`, `ILMORA/Release/SHA256SUMS.txt`, and `release/update-manifest.json`)

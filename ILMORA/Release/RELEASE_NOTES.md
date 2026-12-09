# ILMORA v1.7.0 (Build 8) Release Notes

- **High-Contrast Light Mode Identity & Zero-Duplication UI**: Upgraded the Android Material 3 theme (`IlmoraEmerald` `#0F5132`, `IlmoraAmber` `#B45309`, `IlmoraIvoryBg` `#F8FAF8`, `#FFFFFF` cards) and shared web design tokens with full English LTR and Urdu RTL support.
- **Privacy-Clean Customer Update Experience (`UpdateController`)**: Customer update screen and storefront banners show friendly states only without exposing internal URLs, raw JSON, package IDs, SHA-256 checksums, or debug errors to customers.
- **Centralized BuildConfig Backend & Safe HTML Validation**: Configured `BuildConfig.ILMORA_BACKEND_BASE_URL` as the single source of truth with Admin Settings acting strictly as an optional override, while validating and rejecting HTML/GitHub web page URLs before JSON parsing.
- **Synchronized Release Metadata & SHA-256 Verification**: Unified `versionName = "1.7.0"` and `versionCode = 8` across Android, Web, Backend, and release manifests with normalized APK asset matching and verified SHA-256 checksums.

## Artifact Verification
- **APK File**: `ILMORA_v1.7.0.apk`
- **Package ID**: `com.aistudio.ilmora.kxmpzq`
- **Version**: `1.7.0` (`versionCode: 8`)
- **Signing Cert SHA-256**: `53:CB:52:3F:B1:66:E4:3B:4F:21:CA:CB:1F:26:09:A0:11:7F:3A:EA:33:07:6D:78:D8:4D:47:8F:F8:55:FF:83`
- **Release Tag**: `v1.7.0` (exact APK `sha256` and `apkSizeBytes` are verified and synchronized across `APK/version.json`, `ILMORA/Release/release.json`, and `ILMORA/Release/SHA256SUMS.txt` via `scripts/prepare-release.sh` and `.github/workflows/ilmora-release.yml`)

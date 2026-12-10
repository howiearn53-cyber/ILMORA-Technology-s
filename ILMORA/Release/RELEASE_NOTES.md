# AASANI v1.8.0 (Build 9) Release Notes

- **Customer-Facing Brand Redesign (AASANI — *Life Made Easier.*)**: Rebranded customer-facing screens, adaptive launcher icons, animated 3D splash screen, and Web/PWA storefront to **AASANI** (Urdu: **آسانی**) with official footer attribution **Developed by ILMORA Technology**.
- **Soft Blue & Peach Orange Visual System**: Unified native Material 3 (`AasaniBgSoftBlue` `#EEF5FC`, `AasaniBluePrimary` `#1D63D8`, `AasaniOrangePrimary` `#F26B21`, `AasaniOrangeBright` `#FF8A47`, `#FFFFFF` cards) and CSS light/dark tokens with English LTR and Urdu RTL support.
- **Unified Bottom Drawer & PWA Packaging**: Replaced duplicate detail/quick-view flows with one slide-up/swipe-down product drawer (`renderProductDetailDrawerHtml()`), cleaned mobile 2-column product cards, and bundled `manifest.webmanifest` + `sw.js`.
- **Synchronized Release Metadata & SHA-256 Verification**: Unified `versionName = "1.8.0"` and `versionCode = 9` across Android, Web, Backend, `APK/version.json`, `ILMORA/Release/release.json`, and `release/update-manifest.json`.

## Artifact Verification
- **APK File**: `AASANI_v1.8.0.apk` (also mirrored as `release/AASANI-latest.apk`)
- **Package ID**: `com.aistudio.ilmora.kxmpzq`
- **Version**: `1.8.0` (`versionCode: 9`)
- **Release Tag**: `v1.8.0` (exact APK `sha256` and `apkSizeBytes` are verified and synchronized across `APK/version.json`, `ILMORA/Release/release.json`, `ILMORA/Release/SHA256SUMS.txt`, and `release/update-manifest.json` via `scripts/prepare-release.sh` and `.github/workflows/ilmora-release.yml`)

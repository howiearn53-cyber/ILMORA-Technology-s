# ILMORA Production APK Release Checklist

Use this repeatable checklist before publishing any new AASANI Android APK release so customers receive reliable automatic updates without SHA-256 or signing errors.

## 1. Version & Code Preparation
- [ ] Increment `versionCode` (strictly higher integer, e.g., `10` -> `11`) and update `versionName` (e.g., `"1.9.1"`) in `app/build.gradle.kts`.
- [ ] Keep `applicationId = "com.aistudio.ilmora.kxmpzq"` and `signingConfigs` unchanged so existing customer installations upgrade cleanly without uninstalling.
- [ ] Confirm `ILMORA_UPDATE_MANIFEST_URL` in Secrets / `.env` (or CI variable) points to your permanent public Cloudflare R2 manifest URL (`https://<your-r2-domain>/aasani/manifest.json`).
- [ ] If web UI assets changed, keep `web-dist/index.html` synced with `app/src/main/assets/index.html`.
- [ ] Prepend a `## vX.Y.Z (Build N)` entry to `APK/RELEASE_NOTES.md` and update `ILMORA/Release/RELEASE_NOTES.md`.

## 2. Build, Verify & Certificate Check
- [ ] Run unit & Robolectric tests:
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```
- [ ] Trigger `.github/workflows/ilmora-release.yml` (via `workflow_dispatch` or pushing tag `vX.Y.Z`).
- [ ] Confirm the workflow verifies your keystore certificate SHA-256 equals:
  `53:CB:52:3F:B1:66:E4:3B:4F:21:CA:CB:1F:26:09:A0:11:7F:3A:EA:33:07:6D:78:D8:4D:47:8F:F8:55:FF:83`
- [ ] If running local staging via `scripts/prepare-release.sh`, pass `--r2-base-url https://<your-r2-domain>` so manifests point to `releases/X.Y.Z/AASANI.apk`.

## 3. Approve `ilmora-production` & Verify Cloudflare R2 Delivery
- [ ] Approve the paused `publish_approved_release` job inside GitHub Environment **`ilmora-production`**.
- [ ] Verify the workflow uploads `releases/X.Y.Z/AASANI.apk` (`Cache-Control: public, max-age=31536000, immutable`) and confirms its public HTTPS download matches `apk_sha256`.
- [ ] Verify private GitHub Release `vX.Y.Z` and repository manifests (`version-manifest.json`, `APK/version.json`, `ILMORA/Release/release.json`) are committed cleanly.
- [ ] Confirm `aasani/manifest.json` (`Cache-Control: no-cache, max-age=60`) is updated last and returns valid JSON with the new `version_code`, `download_url`, and `sha256`.

## 4. Upgrade Verification Test (Older Build -> Newer Build)
- [ ] Install an older build (e.g., `v1.9.0` Build 10 signed with the same certificate) on an Android device.
- [ ] Confirm optional updates show **Update Now** + **Later**; test `minimum_supported_version` lock prevents older unsupported versions from continuing until updated.
- [ ] Tap **Update**, grant Unknown App Sources permission if prompted, verify SHA-256 + package ID + signing match passes cleanly, and confirm Android Package Installer upgrades in place without losing local customer profiles, cart, or orders.

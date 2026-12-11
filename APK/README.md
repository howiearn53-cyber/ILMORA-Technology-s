# ILMORA Technologies — Production APK Release & Update Infrastructure

Official repository: `https://github.com/howiearn53-cyber/ILMORA-Technology-s` (**Private**)
Android Application ID (`packageName`): `com.aistudio.ilmora.kxmpzq`
Approved Release Signing SHA-256: `53:CB:52:3F:B1:66:E4:3B:4F:21:CA:CB:1F:26:09:A0:11:7F:3A:EA:33:07:6D:78:D8:4D:47:8F:F8:55:FF:83`
Current Android APK Release: `versionName = "1.9.0"`, `versionCode = 10` (Companion Web App: `1.9.0`)

## Distribution Architecture (Private GitHub + Public Cloudflare R2)

- Source code, release signing secrets, and GitHub Releases remain **private** inside `howiearn53-cyber/ILMORA-Technology-s`.
- Customer devices **never** call unauthenticated private GitHub endpoints (`raw.githubusercontent.com` / `api.github.com`) and **never** embed GitHub PATs or Cloudflare R2 keys.
- Customers check updates exclusively against the permanent public HTTPS Cloudflare R2 manifest URL (`ILMORA_UPDATE_MANIFEST_URL`, e.g., `https://<your-r2-domain>/aasani/manifest.json`) or optional Secure Backend `/api/updates/latest`:
  - **Immutable APK path**: `releases/<versionName>/AASANI.apk` (`Cache-Control: public, max-age=31536000, immutable`)
  - **Mutable manifest path**: `aasani/manifest.json` (`Cache-Control: no-cache, max-age=60`), uploaded **atomically last** only after APK upload, public HTTPS SHA-256 download check, and GitHub Release creation succeed.

## Folder Structure

- `version-manifest.json` — Root release manifest schema synced by CI alongside R2 `aasani/manifest.json` (`app_name`, `package_name`, `version`, `version_code`, `minimum_supported_version`, `minimum_supported_version_code`, `force_update`, `importance`, `release_notes`, `download_url`, `sha256`, `apkSizeBytes`, `signingSha256`, `published_at`).
- `APK/version.json` — Secondary release metadata checked into the private repo (`rollback: true` supported).
- `APK/RELEASE_NOTES.md` — Changelog across AASANI / ILMORA production builds (`v1.0.0` through current release).
- `APK/RELEASE_CHECKLIST.md` — Repeatable step-by-step release and upgrade verification checklist.
- `scripts/prepare-release.sh` — Helper script that inspects the compiled APK via `aapt2`/`apksigner`/`sha256sum` and syncs manifests (`--r2-base-url https://...` sets the Cloudflare R2 APK download URL).
- `APK/WORKFLOW_REFERENCE.yml` — Exact synchronized copy of `.github/workflows/ilmora-release.yml`.

## How Production Releases Work

1. **Automated Build, Certificate Check & Verification (`.github/workflows/ilmora-release.yml`)**
   - Triggers manually via **Actions -> AASANI by ILMORA Production APK Release -> Run workflow** or on pushing a `v*` Git tag (`v1.9.1`, etc.).
   - Validates all signing & Cloudflare R2 secrets, unlocks `ILMORA_KEYSTORE_BASE64`, and verifies the keystore certificate SHA-256 equals `53:CB:52:3F:B1:66:E4:3B:4F:21:CA:CB:1F:26:09:A0:11:7F:3A:EA:33:07:6D:78:D8:4D:47:8F:F8:55:FF:83` (**zero ephemeral keystores**).
   - Enforces `applicationId == com.aistudio.ilmora.kxmpzq`, valid semver `versionName`, strictly increasing `versionCode` (checked against GitHub + live R2 `aasani/manifest.json`), and non-existent immutable R2 path `releases/<versionName>/AASANI.apk`.
   - Executes unit & Robolectric verification (`./gradlew :app:testDebugUnitTest --no-daemon`), builds `:app:assembleRelease` directly with the approved keystore, and runs `apksigner verify` + `aapt2 dump badging`.

2. **Admin Approval Gate (`ilmora-production` Environment)**
   - Job `publish_approved_release` pauses at the protected GitHub Environment **`ilmora-production`**.
   - Only designated Admin reviewers can approve publishing to Cloudflare R2 and customers.

3. **One-Time GitHub & Cloudflare R2 Setup (Owner Action Required)**
   - **Protected Environment**: Create **Settings -> Environments -> `ilmora-production`** with **Required reviewers**.
   - **GitHub Actions Secrets** (**Settings -> Secrets and variables -> Actions**):
     - `ILMORA_KEYSTORE_BASE64`: Single-line Base64 encoding of the keystore containing the approved certificate (`53:CB:52:3F:...`).
     - `ILMORA_KEYSTORE_PASSWORD`: Keystore password.
     - `ILMORA_KEY_ALIAS`: Signing key alias (`androiddebugkey` or your matching alias).
     - `ILMORA_KEY_PASSWORD`: Private key password.
     - `CLOUDFLARE_ACCOUNT_ID`: Cloudflare Account ID for R2 S3 endpoint `https://<account-id>.r2.cloudflarestorage.com`.
     - `CLOUDFLARE_R2_ACCESS_KEY_ID`: R2 API Access Key ID (scoped to the release bucket).
     - `CLOUDFLARE_R2_SECRET_ACCESS_KEY`: R2 API Secret Access Key.
     - `CLOUDFLARE_R2_BUCKET`: Cloudflare R2 bucket name.
     - `CLOUDFLARE_R2_PUBLIC_BASE_URL`: Public HTTPS R2 bucket custom domain or `r2.dev` base URL without trailing slash (e.g., `https://updates.ilmora.pk`).
   - **Android BuildConfig Manifest URL**: Set `ILMORA_UPDATE_MANIFEST_URL=https://<your-r2-domain>/aasani/manifest.json` in AI Studio Secrets (`.env`) or GitHub Actions variables so all customer builds know the permanent manifest URL.
   - **Never commit** `.keystore`, `.jks`, `.env`, passwords, R2 keys, or GitHub PATs into the repository.

4. **Customer Automatic & Manual Updates**
   - `autoUpdateEnabled` defaults to `true`, checking `ILMORA_UPDATE_MANIFEST_URL` every 6 hours (`WorkManager`) and on launch/resume. Failed/offline checks never block normal app usage.
   - Optional updates (`mandatory = false`) show **Update Now** and **Later**. Mandatory updates hide **Later**, and when `minimum_supported_version` / `minimum_supported_version_code` requires upgrading, normal app usage is locked until the update is installed.
   - Pre-install security checks enforce HTTPS-only URLs, SHA-256 match, `packageName == com.aistudio.ilmora.kxmpzq`, strictly higher `versionCode`, matching signing certificate fingerprint, and `FileProvider` handoff with `REQUEST_INSTALL_PACKAGES` guidance.

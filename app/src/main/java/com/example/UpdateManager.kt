package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

import android.util.Log
import java.net.URI

enum class UpdateImportance {
  OPTIONAL,
  IMPORTANT,
  MANDATORY,
}

enum class DownloadPhase(val wireName: String) {
  READY_TO_DOWNLOAD("ready_to_download"),
  STARTING_DOWNLOAD("starting_download"),
  DOWNLOADING("downloading"),
  DOWNLOAD_COMPLETED("download_completed"),
  VERIFICATION_IN_PROGRESS("verification_in_progress"),
  VERIFICATION_FAILED("verification_failed"),
  DOWNLOAD_FAILED("download_failed"),
  READY_TO_INSTALL("ready_to_install"),
  PERMISSION_REQUIRED("permission_required"),
}

class ApkVerificationException(message: String) : IllegalStateException(message)

data class RemoteVersionManifest(
  val versionName: String,
  val versionCode: Int,
  val minSupportedVersionCode: Int,
  val apkDownloadUrl: String,
  val releaseNotes: String,
  val releaseDate: String,
  val updateAvailable: Boolean,
  val mandatory: Boolean,
  val importance: UpdateImportance,
  val source: String,
  val releaseTag: String = "",
  val releaseTitle: String = "",
  val apkSha256: String = "",
  val apkSizeBytes: Long = 0L,
  val packageId: String = "",
  val signingSha256: String = "",
  val hasApkAsset: Boolean = false,
  val validationError: String = "",
  val rollback: Boolean = false,
  val minSupportedVersionName: String = "",
  val requiresMinVersionLock: Boolean = false,
  val isFromCache: Boolean = false,
) {
  val hasTrustedChecksum: Boolean
    get() = UpdateManager.normalizeSha256Hex(apkSha256).length == 64
}

data class UpdateUiState(
  val checking: Boolean = false,
  val showDialog: Boolean = false,
  val mandatory: Boolean = false,
  val requiresMinVersionLock: Boolean = false,
  val importance: UpdateImportance = UpdateImportance.OPTIONAL,
  val versionName: String = "",
  val versionCode: Int = 0,
  val releaseTitle: String = "",
  val releaseTag: String = "",
  val releaseNotes: String = "",
  val releaseDate: String = "",
  val apkUrl: String = "",
  val apkSha256: String = "",
  val signingSha256: String = "",
  val apkSizeBytes: Long = 0L,
  val downloading: Boolean = false,
  val progressPercent: Int = 0,
  val downloadPhase: DownloadPhase = DownloadPhase.READY_TO_DOWNLOAD,
  val checksumVerified: Boolean = false,
  val verifiedApkPath: String? = null,
  val needsUnknownSourcesPermission: Boolean = false,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

sealed class ApkInstallLaunchResult {
  data object InstallerLaunched : ApkInstallLaunchResult()
  data class PermissionRequired(val apkFile: File) : ApkInstallLaunchResult()
}

data class UpdateCacheFiles(
  val partFile: File,
  val etagFile: File,
  val apkFile: File,
)

object UpdateManager {
  private val jsonMedia = "application/json; charset=utf-8".toMediaType()
  private val checkMutex = Mutex()
  private val downloadMutex = Mutex()

  private val httpClient
    get() = IlmoraHttpClient.shared

  suspend fun checkForUpdates(
    context: Context,
    config: IlmoraNativeConfig = IlmoraConfigStore.loadConfig(context),
  ): Result<RemoteVersionManifest> =
    withContext(Dispatchers.IO) {
      checkMutex.withLock {
        val installedCode = getInstalledVersionCode(context).toInt()
        val installedName = getInstalledVersionName(context)
        val packageId = context.packageName.ifBlank { BuildConfig.APPLICATION_ID }
        val isOnline = ConnectivityObserver(context).isCurrentlyOnline()

        if (!isOnline) {
          val cached =
            loadValidatedCachedManifest(
              context = context,
              currentVersionCode = installedCode,
              currentVersionName = installedName,
              expectedPackageId = packageId,
            )
          if (cached != null) {
            return@withLock Result.success(cached)
          }
          return@withLock Result.failure(
            IllegalStateException(
              "No internet connection. Connect to Wi-Fi or mobile data to check for AASANI updates."
            )
          )
        }

        val networkAttempt =
          runCatching {
            val backendUrl = IlmoraConfigStore.normalizeBackendApiBaseUrl(config.backendBaseUrl)
            val owner = config.githubOwner.trim()
            val repo = config.githubRepo.trim()
            val isOfficialPrivate = IlmoraConfigStore.isOfficialPrivateRepo(owner, repo)
            val rawManifestUrl = config.updateManifestUrl.trim()
            val manifestUrl = IlmoraConfigStore.normalizeManifestUrl(rawManifestUrl)

            if (config.shareVersionTelemetry && backendUrl.isNotEmpty()) {
              runCatching { reportAnonymousVersionTelemetry(backendUrl, installedCode, installedName) }
            }

            val result =
              when {
                manifestUrl.isNotEmpty() -> {
                  runCatching {
                      fetchManifestBlocking(
                        manifestUrl = manifestUrl,
                        currentVersionCode = installedCode,
                        currentVersionName = installedName,
                        expectedPackageId = packageId,
                      )
                    }
                    .getOrElse { manifestErr ->
                      if (backendUrl.isNotEmpty()) {
                        fetchManifestBlocking(
                          manifestUrl = "$backendUrl/api/updates/latest",
                          currentVersionCode = installedCode,
                          currentVersionName = installedName,
                          expectedPackageId = packageId,
                        )
                      } else if (!isOfficialPrivate && owner.isNotBlank() && repo.isNotBlank()) {
                        fetchOfficialGitHubOrStableBlocking(
                          owner = owner,
                          repo = repo,
                          assetPattern = config.githubAssetPattern,
                          fallbackManifestUrl = manifestUrl,
                          currentVersionCode = installedCode,
                          currentVersionName = installedName,
                          expectedPackageId = packageId,
                        )
                      } else {
                        throw manifestErr
                      }
                    }
                }
                backendUrl.isNotEmpty() -> {
                  runCatching {
                      fetchManifestBlocking(
                        manifestUrl = "$backendUrl/api/updates/latest",
                        currentVersionCode = installedCode,
                        currentVersionName = installedName,
                        expectedPackageId = packageId,
                      )
                    }
                    .getOrElse { backendErr ->
                      if (!isOfficialPrivate && owner.isNotBlank() && repo.isNotBlank()) {
                        fetchOfficialGitHubOrStableBlocking(
                          owner = owner,
                          repo = repo,
                          assetPattern = config.githubAssetPattern,
                          fallbackManifestUrl = manifestUrl,
                          currentVersionCode = installedCode,
                          currentVersionName = installedName,
                          expectedPackageId = packageId,
                        )
                      } else {
                        throw backendErr
                      }
                    }
                }
                !isOfficialPrivate && owner.isNotBlank() && repo.isNotBlank() ->
                  fetchOfficialGitHubOrStableBlocking(
                    owner = owner,
                    repo = repo,
                    assetPattern = config.githubAssetPattern,
                    fallbackManifestUrl = manifestUrl,
                    currentVersionCode = installedCode,
                    currentVersionName = installedName,
                    expectedPackageId = packageId,
                  )
                else ->
                  error(
                    "Update manifest endpoint is not configured yet. Configure ILMORA_UPDATE_MANIFEST_URL (Cloudflare R2 public manifest) or Secure Backend."
                  )
              }

            if (result.validationError.isNotBlank()) {
              error(result.validationError)
            }

            if (result.updateAvailable) {
              if (!isDirectApkAssetUrl(result.apkDownloadUrl)) {
                error(
                  "Update v${result.versionName} was announced, but its download URL does not point to a valid HTTPS .apk asset."
                )
              }
              val probe =
                probeApkAssetReachability(
                  apkUrl = result.apkDownloadUrl,
                  owner = if (isOfficialPrivate) "" else owner,
                  repo = if (isOfficialPrivate) "" else repo,
                  releaseTag = result.releaseTag.ifBlank { "v${result.versionName}" },
                )
              if (!probe.reachable) {
                error(probe.errorMessage)
              }
            }

            IlmoraConfigStore.saveCachedManifestJson(context, serializeManifestForCacheJson(result))
            IlmoraConfigStore.recordUpdateCheckTimestamp(context)
            result
          }

        if (networkAttempt.isFailure) {
          val err = networkAttempt.exceptionOrNull()
          val msgLow = err?.message?.lowercase(Locale.US).orEmpty()
          val isTransientOrRateLimited =
            err is java.io.IOException ||
              msgLow.contains("rate limit") ||
              msgLow.contains("403") ||
              msgLow.contains("429") ||
              msgLow.contains("timeout") ||
              msgLow.contains("timed out") ||
              msgLow.contains("unable to resolve host")
          if (isTransientOrRateLimited) {
            val cached =
              loadValidatedCachedManifest(
                context = context,
                currentVersionCode = installedCode,
                currentVersionName = installedName,
                expectedPackageId = packageId,
              )
            if (cached != null) {
              return@withLock Result.success(cached)
            }
          }
        }

        networkAttempt
      }
    }

  private fun loadValidatedCachedManifest(
    context: Context,
    currentVersionCode: Int,
    currentVersionName: String,
    expectedPackageId: String,
  ): RemoteVersionManifest? {
    val cachedJson = IlmoraConfigStore.loadCachedManifestJson(context)
    if (cachedJson.isBlank()) return null
    val parsed =
      runCatching {
          parseManifestJson(
            body = cachedJson,
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName,
            expectedPackageId = expectedPackageId,
          )
        }
        .getOrNull() ?: return null
    if (parsed.validationError.isNotBlank()) return null
    return parsed.copy(isFromCache = true, source = "cached_manifest")
  }

  private fun serializeManifestForCacheJson(manifest: RemoteVersionManifest): String {
    return JSONObject()
      .put("app_name", manifest.releaseTitle.ifBlank { "AASANI" })
      .put("version", manifest.versionName)
      .put("version_code", manifest.versionCode)
      .put("minimum_supported_version", manifest.minSupportedVersionName.ifBlank { "1.0.0" })
      .put("minimum_supported_version_code", manifest.minSupportedVersionCode)
      .put("force_update", manifest.mandatory)
      .put("importance", manifest.importance.name.lowercase(Locale.US))
      .put("release_notes", manifest.releaseNotes)
      .put("download_url", manifest.apkDownloadUrl)
      .put("sha256", manifest.apkSha256)
      .put("published_at", manifest.releaseDate)
      .put("releaseTag", manifest.releaseTag)
      .put("releaseTitle", manifest.releaseTitle)
      .put("apkSizeBytes", manifest.apkSizeBytes)
      .put("packageId", manifest.packageId)
      .put("signingSha256", manifest.signingSha256)
      .put("rollback", manifest.rollback)
      .toString()
  }

  private fun fetchOfficialGitHubOrStableBlocking(
    owner: String,
    repo: String,
    assetPattern: String,
    fallbackManifestUrl: String = "",
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    expectedPackageId: String = BuildConfig.APPLICATION_ID,
  ): RemoteVersionManifest {
    val primaryManifestUrl =
      fallbackManifestUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
        ?: IlmoraConfigStore.buildPrimaryManifestUrl(owner, repo)
    val rawPrimary =
      runCatching {
          fetchManifestBlocking(
            manifestUrl = primaryManifestUrl,
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName,
            expectedPackageId = expectedPackageId,
          )
        }
        .getOrNull()
        ?.takeIf { it.validationError.isBlank() }

    val stableUrl = IlmoraConfigStore.buildStableMetadataUrl(owner, repo)
    val rawStable =
      runCatching {
          fetchManifestBlocking(
            manifestUrl = stableUrl,
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName,
            expectedPackageId = expectedPackageId,
          )
        }
        .getOrNull()
        ?.takeIf { it.validationError.isBlank() }

    val preferredManifest =
      when {
        rawStable != null && rawStable.rollback && rawStable.hasTrustedChecksum -> rawStable
        rawPrimary != null && rawStable != null ->
          when {
            rawPrimary.versionCode > rawStable.versionCode -> rawPrimary
            rawStable.versionCode > rawPrimary.versionCode -> rawStable
            rawPrimary.hasTrustedChecksum -> mergeManifestMetadata(rawPrimary, rawStable)
            else -> mergeManifestMetadata(rawStable, rawPrimary)
          }
        else -> rawPrimary ?: rawStable
      }

    val releaseResult =
      runCatching {
        fetchLatestGitHubReleaseBlocking(
          owner = owner,
          repo = repo,
          assetPattern = assetPattern,
          fallbackManifestUrl = primaryManifestUrl,
          currentVersionCode = currentVersionCode,
          currentVersionName = currentVersionName,
        )
      }

    val rawGh = releaseResult.getOrNull()
    val ghValid0 = rawGh?.takeIf { it.validationError.isBlank() }

    // If manifest announces a newer version tag whose release wasn't matched by /releases/latest,
    // query that exact tag on GitHub Releases so we always use the real browser_download_url.
    val taggedGh =
      if (
        preferredManifest != null &&
          preferredManifest.updateAvailable &&
          (ghValid0 == null || ghValid0.versionCode != preferredManifest.versionCode)
      ) {
        val targetTag = preferredManifest.releaseTag.ifBlank { "v${preferredManifest.versionName}" }
        runCatching {
            fetchGitHubReleaseByTagBlocking(
              owner = owner,
              repo = repo,
              tag = targetTag,
              assetPattern = assetPattern,
              currentVersionCode = currentVersionCode,
              currentVersionName = currentVersionName,
            )
          }
          .getOrNull()
          ?.takeIf { it.validationError.isBlank() && it.hasApkAsset }
      } else {
        null
      }

    val ghValid = taggedGh ?: ghValid0

    val enrichedStable =
      if (preferredManifest != null && !preferredManifest.hasTrustedChecksum && ghValid != null && ghValid.versionCode == preferredManifest.versionCode) {
        mergeManifestMetadata(preferredManifest, ghValid)
      } else if (preferredManifest != null && !preferredManifest.hasTrustedChecksum && preferredManifest.updateAvailable) {
        enrichWithRepoReleaseMetadataBlocking(owner, repo, preferredManifest, currentVersionCode, currentVersionName)
      } else {
        preferredManifest
      }

    val enrichedGh =
      if (ghValid != null && !ghValid.hasTrustedChecksum && enrichedStable != null && enrichedStable.versionCode == ghValid.versionCode) {
        mergeManifestMetadata(ghValid, enrichedStable)
      } else if (ghValid != null && !ghValid.hasTrustedChecksum && ghValid.updateAvailable) {
        enrichWithRepoReleaseMetadataBlocking(owner, repo, ghValid, currentVersionCode, currentVersionName)
      } else {
        ghValid
      }

    // Admin rollback pin: authoritative when APK/version.json explicitly sets rollback=true with valid checksum
    if (enrichedStable != null && enrichedStable.rollback && enrichedStable.hasTrustedChecksum) {
      return enrichedStable
    }

    if (enrichedGh != null && enrichedStable != null) {
      return when {
        enrichedStable.versionCode > enrichedGh.versionCode && enrichedStable.hasTrustedChecksum ->
          enrichedStable
        enrichedStable.versionCode == enrichedGh.versionCode ->
          if (enrichedStable.hasTrustedChecksum) mergeManifestMetadata(enrichedStable, enrichedGh)
          else if (enrichedGh.hasApkAsset) mergeManifestMetadata(enrichedGh, enrichedStable)
          else mergeManifestMetadata(enrichedStable, enrichedGh)
        enrichedGh.updateAvailable && enrichedGh.hasTrustedChecksum ->
          enrichedGh
        enrichedStable.versionCode > enrichedGh.versionCode ->
          enrichedStable
        else -> enrichedGh
      }
    }

    if (enrichedStable != null) return enrichedStable
    if (enrichedGh != null) return enrichedGh

    return releaseResult.getOrThrow()
  }

  private fun mergeManifestMetadata(
    primary: RemoteVersionManifest,
    secondary: RemoteVersionManifest,
  ): RemoteVersionManifest {
    if (primary.versionCode != secondary.versionCode) return primary
    val mergedSha = normalizeSha256Hex(primary.apkSha256).ifEmpty { normalizeSha256Hex(secondary.apkSha256) }
    val mergedSigning = primary.signingSha256.ifBlank { secondary.signingSha256 }
    val mergedSize = if (primary.apkSizeBytes > 0L) primary.apkSizeBytes else secondary.apkSizeBytes
    val mergedUrl = primary.apkDownloadUrl.takeIf { isDirectApkAssetUrl(it) } ?: secondary.apkDownloadUrl
    val mergedNotes = primary.releaseNotes.ifBlank { secondary.releaseNotes }
    val mergedTitle = primary.releaseTitle.ifBlank { secondary.releaseTitle }
    val mergedDate = primary.releaseDate.ifBlank { secondary.releaseDate }
    val mergedPkg = primary.packageId.ifBlank { secondary.packageId }
    val mergedTag = primary.releaseTag.ifBlank { secondary.releaseTag }
    return primary.copy(
      apkDownloadUrl = mergedUrl,
      apkSha256 = mergedSha,
      signingSha256 = mergedSigning,
      apkSizeBytes = mergedSize,
      releaseNotes = mergedNotes,
      releaseTitle = mergedTitle,
      releaseDate = mergedDate,
      packageId = mergedPkg,
      releaseTag = mergedTag,
      hasApkAsset = isDirectApkAssetUrl(mergedUrl),
    )
  }

  private fun enrichWithRepoReleaseMetadataBlocking(
    owner: String,
    repo: String,
    candidate: RemoteVersionManifest,
    currentVersionCode: Int,
    currentVersionName: String,
  ): RemoteVersionManifest {
    if (candidate.hasTrustedChecksum) return candidate
    var updated = candidate
    val repoReleaseUrl = IlmoraConfigStore.buildRepoReleaseMetadataUrl(owner, repo)
    val repoRelManifest =
      runCatching { fetchManifestBlocking(repoReleaseUrl, currentVersionCode, currentVersionName) }
        .getOrNull()
    if (repoRelManifest != null && repoRelManifest.validationError.isBlank() && repoRelManifest.versionCode == candidate.versionCode) {
      updated = mergeManifestMetadata(updated, repoRelManifest)
    }
    if (!updated.hasTrustedChecksum) {
      val sumsUrl = IlmoraConfigStore.buildRepoShaSumsUrl(owner, repo)
      val sumsText = runCatching { fetchTextBlocking(sumsUrl) }.getOrNull().orEmpty()
      val apkFileName = updated.apkDownloadUrl.substringAfterLast('/').substringBefore('?')
      if (sumsText.isNotBlank() && repoRelManifest?.versionCode == updated.versionCode) {
        val extracted = extractSha256FromChecksumText(sumsText, apkFileName)
        if (extracted.isNotEmpty()) {
          updated = updated.copy(apkSha256 = extracted)
        }
      }
    }
    return updated
  }

  private fun reportAnonymousVersionTelemetry(
    backendUrl: String,
    versionCode: Int = BuildConfig.VERSION_CODE,
    versionName: String = BuildConfig.VERSION_NAME,
  ) {
    val payload =
      JSONObject()
        .put("versionCode", versionCode)
        .put("versionName", versionName)
        .put("platform", "android")
        .toString()
    val req =
      Request.Builder()
        .url("$backendUrl/api/updates/telemetry")
        .header("User-Agent", IlmoraHttpClient.userAgent)
        .post(payload.toRequestBody(jsonMedia))
        .build()
    httpClient.newCall(req).execute().close()
  }

  suspend fun fetchManifest(manifestUrl: String): Result<RemoteVersionManifest> =
    withContext(Dispatchers.IO) {
      runCatching { fetchManifestBlocking(manifestUrl) }
    }

  private fun fetchManifestBlocking(
    manifestUrl: String,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    expectedPackageId: String = BuildConfig.APPLICATION_ID,
  ): RemoteVersionManifest {
    val trimmed = IlmoraConfigStore.validateManifestUrl(manifestUrl)
    require(trimmed.startsWith("https://", ignoreCase = true)) {
      "Update manifest URL must use HTTPS."
    }
    val request =
      Request.Builder()
        .url(trimmed)
        .header("Accept", "application/json")
        .header("User-Agent", IlmoraHttpClient.userAgent)
        .get()
        .build()

    httpClient.newCall(request).execute().use { response ->
      val contentType = response.header("Content-Type")
      val body = response.body?.string()?.trim().orEmpty()
      if (!response.isSuccessful) {
        if (response.code == 401 || response.code == 403 || response.code == 429) {
          error(IlmoraHttpClient.formatGitHubHttpError(response, body))
        }
        error("Update check failed with HTTP ${response.code}.")
      }
      require(body.isNotEmpty()) { "Empty version manifest response." }
      if (IlmoraHttpClient.looksLikeHtmlResponse(body, contentType)) {
        error("Update endpoint returned an HTML web page instead of a JSON manifest.")
      }
      return parseManifestJson(
        body = body,
        currentVersionCode = currentVersionCode,
        currentVersionName = currentVersionName,
        expectedPackageId = expectedPackageId,
      )
    }
  }

  private fun fetchTextBlocking(url: String, acceptHeader: String = "text/plain, application/json"): String? {
    val trimmed = url.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true)) return null
    val request =
      Request.Builder()
        .url(trimmed)
        .header("Accept", acceptHeader)
        .header("User-Agent", IlmoraHttpClient.userAgent)
        .get()
        .build()
    return httpClient.newCall(request).execute().use { resp ->
      if (resp.isSuccessful) resp.body?.string()?.trim() else null
    }
  }

  private fun fetchLatestGitHubReleaseBlocking(
    owner: String,
    repo: String,
    assetPattern: String,
    fallbackManifestUrl: String = "",
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
  ): RemoteVersionManifest {
    require(isValidGitHubSegment(owner) && isValidGitHubSegment(repo)) {
      "Invalid GitHub repository owner or name."
    }

    val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
    val req =
      Request.Builder()
        .url(apiUrl)
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", IlmoraHttpClient.userAgent)
        .get()
        .build()

    httpClient.newCall(req).execute().use { response ->
      val contentType = response.header("Content-Type")
      val raw = response.body?.string()?.trim().orEmpty()
      if (response.code == 401 || response.code == 403 || response.code == 429) {
        error(IlmoraHttpClient.formatGitHubHttpError(response, raw))
      }
      if (response.code == 404) {
        if (fallbackManifestUrl.startsWith("https://", ignoreCase = true)) {
          return fetchManifestBlocking(fallbackManifestUrl, currentVersionCode, currentVersionName)
        }
        error(diagnoseGitHub404(owner, repo))
      }
      if (!response.isSuccessful) {
        error("GitHub Releases API returned HTTP ${response.code}.")
      }
      val releaseObj = IlmoraHttpClient.parseJsonObjectSafe(raw, contentType, "GitHub Releases API")

      return parseGitHubReleaseJsonObject(
        releaseObj = releaseObj,
        releaseRaw = raw,
        assetPattern = assetPattern,
        currentVersionCode = currentVersionCode,
        currentVersionName = currentVersionName,
      )
    }
  }

  private fun fetchGitHubReleaseByTagBlocking(
    owner: String,
    repo: String,
    tag: String,
    assetPattern: String,
    currentVersionCode: Int,
    currentVersionName: String,
  ): RemoteVersionManifest? {
    if (!isValidGitHubSegment(owner) || !isValidGitHubSegment(repo) || tag.isBlank()) return null
    val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/tags/${Uri.encode(tag)}"
    val req =
      Request.Builder()
        .url(apiUrl)
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", IlmoraHttpClient.userAgent)
        .get()
        .build()

    return httpClient.newCall(req).execute().use { response ->
      if (!response.isSuccessful) return@use null
      val contentType = response.header("Content-Type")
      val raw = response.body?.string()?.trim().orEmpty()
      val releaseObj = IlmoraHttpClient.parseJsonObjectSafe(raw, contentType, "GitHub Release Tag API")
      parseGitHubReleaseJsonObject(
        releaseObj = releaseObj,
        releaseRaw = raw,
        assetPattern = assetPattern,
        currentVersionCode = currentVersionCode,
        currentVersionName = currentVersionName,
      )
    }
  }

  private fun parseGitHubReleaseJsonObject(
    releaseObj: JSONObject,
    releaseRaw: String,
    assetPattern: String,
    currentVersionCode: Int,
    currentVersionName: String,
  ): RemoteVersionManifest {
    var companionManifestJson: String? = null
    var companionChecksumHex = ""
    val assets = releaseObj.optJSONArray("assets")
    val preferredApk = selectPreferredApkAsset(assets, assetPattern)
    val preferredApkFileName = preferredApk?.name.orEmpty()
    if (assets != null) {
      for (i in 0 until assets.length()) {
        val a = assets.optJSONObject(i) ?: continue
        val name = a.optString("name", "").lowercase(Locale.US)
        val url = a.optString("browser_download_url", "").trim()
        if (!url.startsWith("https://", ignoreCase = true)) continue
        if (
          companionManifestJson == null &&
            (name == "version.json" || name == "ilmora-version.json" || name == "manifest.json")
        ) {
          companionManifestJson = runCatching { fetchTextBlocking(url, "application/json") }.getOrNull()
        } else if (
          companionChecksumHex.isEmpty() &&
            (name.endsWith(".sha256") || name == "sha256sums.txt" || name == "checksums.txt")
        ) {
          val rawSum = runCatching { fetchTextBlocking(url) }.getOrNull().orEmpty()
          companionChecksumHex = extractSha256FromChecksumText(rawSum, preferredApkFileName)
        }
      }
    }

    return parseGitHubReleaseJson(
      releaseRaw = releaseRaw,
      companionManifestRaw = companionManifestJson,
      assetPattern = assetPattern,
      currentVersionCode = currentVersionCode,
      currentVersionName = currentVersionName,
      companionChecksumHex = companionChecksumHex,
    )
  }

  /**
   * When `/releases/latest` returns HTTP 404, distinguish cleanly between:
   * - Repo does not exist or is Private (HTTP 404 on `/repos/owner/repo`)
   * - Repo is Public with only Draft/Pre-release entries
   * - Repo is Public with 0 published releases
   */
  private fun diagnoseGitHub404(owner: String, repo: String): String {
    val repoReq =
      Request.Builder()
        .url("https://api.github.com/repos/$owner/$repo")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", IlmoraHttpClient.userAgent)
        .get()
        .build()

    val repoCheck =
      runCatching {
          httpClient.newCall(repoReq).execute().use { r ->
            val b = r.body?.string().orEmpty()
            when (r.code) {
              404 ->
                "GitHub repository '$owner/$repo' was not found or is private (HTTP 404). Customer devices should use the public Cloudflare R2 manifest endpoint."
              401, 403, 429 -> IlmoraHttpClient.formatGitHubHttpError(r, b)
              in 200..299 -> ""
              else -> "GitHub repository check failed (HTTP ${r.code})."
            }
          }
        }
        .getOrElse {
          return "Unable to verify GitHub repository $owner/$repo: ${it.localizedMessage ?: "network error"}."
        }

    if (repoCheck.isNotBlank()) return repoCheck

    val listReq =
      Request.Builder()
        .url("https://api.github.com/repos/$owner/$repo/releases?per_page=10")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")
        .header("User-Agent", IlmoraHttpClient.userAgent)
        .get()
        .build()

    val hasPreOrDraft =
      runCatching {
          httpClient.newCall(listReq).execute().use { r ->
            if (!r.isSuccessful) false
            else {
              val arr = JSONArray(r.body?.string().orEmpty().ifBlank { "[]" })
              arr.length() > 0
            }
          }
        }
        .getOrDefault(false)

    return if (hasPreOrDraft) {
      "Repository '$owner/$repo' only has draft or pre-release entries. Publish a stable GitHub Release with a signed .apk asset."
    } else {
      "Repository '$owner/$repo' is public, but no GitHub Release has been published yet."
    }
  }

  fun parseManifestJson(
    body: String,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    expectedPackageId: String = BuildConfig.APPLICATION_ID,
  ): RemoteVersionManifest {
    val json = IlmoraHttpClient.parseJsonObjectSafe(body, contextLabel = "Update manifest")
    val rawVersionName =
      json.optString("versionName", "").ifBlank {
        json.optString("latestVersionName", "").ifBlank {
          json.optString("version", "")
        }
      }
    val versionName = sanitizeSemverVersionName(rawVersionName, currentVersionName)
    val versionCode =
      when {
        json.has("versionCode") -> json.optInt("versionCode", currentVersionCode)
        json.has("latestVersionCode") -> json.optInt("latestVersionCode", currentVersionCode)
        json.has("version_code") -> json.optInt("version_code", currentVersionCode)
        else -> currentVersionCode
      }
    var minCode =
      when {
        json.has("minimum_supported_version_code") -> json.optInt("minimum_supported_version_code", 1)
        json.has("minSupportedVersionCode") -> json.optInt("minSupportedVersionCode", 1)
        else -> 1
      }
    var minSupportedVersionName = ""
    val rawMinSupportedObj =
      when {
        json.has("minimum_supported_version") -> json.opt("minimum_supported_version")
        json.has("minimumSupportedVersion") -> json.opt("minimumSupportedVersion")
        json.has("minSupportedVersion") -> json.opt("minSupportedVersion")
        else -> null
      }
    when (rawMinSupportedObj) {
      is Number -> if (!json.has("minimum_supported_version_code") && !json.has("minSupportedVersionCode")) {
        minCode = rawMinSupportedObj.toInt().coerceAtLeast(1)
      }
      is String -> {
        val cleanMin = rawMinSupportedObj.trim()
        val asInt = cleanMin.toIntOrNull()
        if (asInt != null) {
          if (!json.has("minimum_supported_version_code") && !json.has("minSupportedVersionCode")) {
            minCode = asInt.coerceAtLeast(1)
          }
        } else {
          val parsedSemver = sanitizeSemverVersionName(cleanMin, "")
          if (parsedSemver.isNotBlank()) {
            minSupportedVersionName = parsedSemver
          }
        }
      }
    }
    if (minSupportedVersionName.isBlank()) {
      val explicitMinSemver =
        json.optString("minSupportedVersionName", "").ifBlank {
          json.optString("minimumSupportedVersionName", "")
        }
      minSupportedVersionName = sanitizeSemverVersionName(explicitMinSemver, "")
    }

    val apkUrl =
      json.optString("apkDownloadUrl", "").trim().ifBlank {
        json.optString("apkUrl", "").trim().ifBlank {
          json.optString("download_url", "").trim()
        }
      }
    val releaseTitle =
      json.optString("releaseTitle", "").trim().ifBlank {
        json.optString("app_name", "").trim().ifBlank {
          json.optString("appName", "").trim()
        }
      }
    val releaseTag =
      json.optString("releaseTag", "").trim().ifBlank {
        json.optString("release_tag", "").trim()
      }
    val releaseNotes =
      json.optString("releaseNotes", "").trim().ifBlank {
        json.optString("release_notes", "").trim()
      }
    val releaseDate =
      json.optString("releaseDate", "").trim().ifBlank {
        json.optString("published_at", "").trim().ifBlank {
          json.optString("release_date", "").trim()
        }
      }.let { if (it.length >= 10) it else it }
    val apkSha256 =
      normalizeSha256Hex(
        json.optString("apkSha256", "").ifBlank { json.optString("sha256", "") }
      )
    val apkSizeBytes =
      when {
        json.has("apkSizeBytes") -> json.optLong("apkSizeBytes", 0L)
        json.has("apk_size_bytes") -> json.optLong("apk_size_bytes", 0L)
        json.has("size_bytes") -> json.optLong("size_bytes", 0L)
        else -> 0L
      }
    val packageId =
      json.optString("packageId", "").trim().ifBlank {
        json.optString("packageName", "").trim().ifBlank {
          json.optString("package_id", "").trim()
        }
      }
    val signingSha256 = json.optString("signingSha256", "").trim().uppercase(Locale.US)
    val rollbackFlag = json.optBoolean("rollback", false)

    val rawMandatory =
      when {
        json.has("mandatoryUpdate") -> json.optBoolean("mandatoryUpdate", false)
        json.has("mandatory") -> json.optBoolean("mandatory", false)
        json.has("force_update") -> json.optBoolean("force_update", false)
        json.has("forceUpdate") -> json.optBoolean("forceUpdate", false)
        else -> false
      }
    val rawImportance = json.optString("importance", "").trim().lowercase(Locale.US)
    val belowMinSemver =
      minSupportedVersionName.isNotBlank() && compareSemver(currentVersionName, minSupportedVersionName) < 0
    val flagAvailable = json.optBoolean("updateAvailable", versionCode > currentVersionCode)
    val requiresMinVersionLock = (currentVersionCode < minCode) || belowMinSemver

    val isMandatory =
      rawMandatory ||
        rawImportance == "mandatory" ||
        requiresMinVersionLock
    val importance =
      when {
        isMandatory -> UpdateImportance.MANDATORY
        rawImportance == "important" -> UpdateImportance.IMPORTANT
        else -> UpdateImportance.OPTIONAL
      }
    val isNewerByCode = versionCode > currentVersionCode
    val isNewer = (flagAvailable && isNewerByCode) || requiresMinVersionLock
    val validApkUrl = isDirectApkAssetUrl(apkUrl)
    val pkgMismatch = packageId.isNotBlank() && packageId != expectedPackageId

    val validationError =
      when {
        pkgMismatch ->
          "Release package ID mismatch ($packageId). Expected $expectedPackageId."
        isNewer && !validApkUrl ->
          "Update v$versionName (Build $versionCode) was announced, but no valid HTTPS .apk asset URL was attached."
        else -> ""
      }

    return RemoteVersionManifest(
      versionName = versionName,
      versionCode = versionCode,
      minSupportedVersionCode = minCode,
      apkDownloadUrl = apkUrl,
      releaseNotes = releaseNotes,
      releaseDate = releaseDate,
      updateAvailable = isNewer && validApkUrl && !pkgMismatch,
      mandatory = isMandatory,
      importance = importance,
      source = json.optString("source", "manifest_json").ifBlank { "manifest_json" },
      releaseTag = releaseTag,
      releaseTitle = releaseTitle,
      apkSha256 = apkSha256,
      apkSizeBytes = apkSizeBytes,
      packageId = packageId,
      signingSha256 = signingSha256,
      hasApkAsset = validApkUrl,
      validationError = validationError,
      rollback = rollbackFlag,
      minSupportedVersionName = minSupportedVersionName,
      requiresMinVersionLock = requiresMinVersionLock,
    )
  }

  fun parseGitHubReleaseJson(
    releaseRaw: String,
    companionManifestRaw: String? = null,
    assetPattern: String = ".apk",
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    expectedPackageId: String = BuildConfig.APPLICATION_ID,
    companionChecksumHex: String = "",
  ): RemoteVersionManifest {
    val releaseObj = IlmoraHttpClient.parseJsonObjectSafe(releaseRaw, contextLabel = "GitHub release")
    val tag = releaseObj.optString("tag_name", "").trim()
    val relTitle = releaseObj.optString("name", "").trim()
    val relBody = releaseObj.optString("body", "").trim()
    val htmlUrl = releaseObj.optString("html_url", "").trim()
    val publishedAt = releaseObj.optString("published_at", "").trim()
    val isDraft = releaseObj.optBoolean("draft", false)
    val isPrerelease = releaseObj.optBoolean("prerelease", false)
    val assets = releaseObj.optJSONArray("assets")

    val selectedApk =
      selectPreferredApkAsset(assets, assetPattern)
        ?.takeIf { it.url != htmlUrl }
    val resolvedApkUrl = selectedApk?.url.orEmpty()
    val resolvedApkSize = selectedApk?.sizeBytes ?: 0L
    val resolvedAssetSha = selectedApk?.digestSha256.orEmpty()
    val hasValidAssetUrl = isDirectApkAssetUrl(resolvedApkUrl)

    if (isDraft || isPrerelease) {
      return RemoteVersionManifest(
        versionName =
          sanitizeSemverVersionName(tag, "")
            .ifBlank { sanitizeSemverVersionName(relTitle, currentVersionName) },
        versionCode = currentVersionCode,
        minSupportedVersionCode = 1,
        apkDownloadUrl = resolvedApkUrl,
        releaseNotes = relBody,
        releaseDate = publishedAt.take(10),
        updateAvailable = false,
        mandatory = false,
        importance = UpdateImportance.OPTIONAL,
        source = "github_releases",
        releaseTag = tag,
        releaseTitle = relTitle.ifBlank { "AASANI $tag" },
        apkSha256 = resolvedAssetSha,
        apkSizeBytes = resolvedApkSize,
        hasApkAsset = hasValidAssetUrl,
        validationError =
          if (isDraft) "Draft GitHub release '$tag' ignored."
          else "Pre-release GitHub build '$tag' ignored.",
      )
    }

    if (!companionManifestRaw.isNullOrBlank()) {
      val parsedManifest =
        parseManifestJson(
          body = companionManifestRaw,
          currentVersionCode = currentVersionCode,
          currentVersionName = currentVersionName,
          expectedPackageId = expectedPackageId,
        )
      val finalApkUrl =
        parsedManifest.apkDownloadUrl.takeIf { isDirectApkAssetUrl(it) } ?: resolvedApkUrl
      val finalNotes = parsedManifest.releaseNotes.ifBlank { relBody }
      val finalDate = parsedManifest.releaseDate.ifBlank { publishedAt.take(10) }
      val cleanCompanionSha = normalizeSha256Hex(companionChecksumHex)
      val finalSha =
        parsedManifest.apkSha256
          .ifBlank { resolvedAssetSha }
          .ifBlank { cleanCompanionSha }
      val finalSize = if (parsedManifest.apkSizeBytes > 0L) parsedManifest.apkSizeBytes else resolvedApkSize
      val finalTitle = parsedManifest.releaseTitle.ifBlank { relTitle.ifBlank { "AASANI $tag" } }
      val finalHasApk = isDirectApkAssetUrl(finalApkUrl)
      val pkgMismatch =
        parsedManifest.packageId.isNotBlank() && parsedManifest.packageId != expectedPackageId
      val isNewer =
        (parsedManifest.versionCode > currentVersionCode) ||
          (currentVersionCode < parsedManifest.minSupportedVersionCode)
      val errMsg =
        when {
          pkgMismatch ->
            "Release package ID mismatch (${parsedManifest.packageId}). Expected $expectedPackageId."
          isNewer && !finalHasApk ->
            "Release ${tag.ifBlank { parsedManifest.versionName }} is published on GitHub, but no installable .apk asset is attached."
          else -> ""
        }
      return parsedManifest.copy(
        apkDownloadUrl = finalApkUrl,
        releaseNotes = finalNotes,
        releaseDate = finalDate,
        releaseTitle = finalTitle,
        apkSha256 = finalSha,
        apkSizeBytes = finalSize,
        updateAvailable = isNewer && finalHasApk && !pkgMismatch,
        source = "github_releases",
        releaseTag = parsedManifest.releaseTag.ifBlank { tag },
        hasApkAsset = finalHasApk,
        validationError = errMsg,
      )
    }

    val metaFromBody = extractMetadataFromReleaseBody(relBody)
    val parsedTagVersion =
      sanitizeSemverVersionName(tag, "")
        .ifBlank { sanitizeSemverVersionName(relTitle, "") }
        .ifBlank { sanitizeSemverVersionName(selectedApk?.name.orEmpty(), "") }
    val versionName =
      metaFromBody.versionName
        ?.let { sanitizeSemverVersionName(it, "") }
        ?.ifBlank { null }
        ?: parsedTagVersion.ifBlank { currentVersionName }
    val cleanCompanionSha = normalizeSha256Hex(companionChecksumHex)
    val resolvedSha =
      metaFromBody.apkSha256
        .ifBlank { resolvedAssetSha }
        .ifBlank { cleanCompanionSha }

    val versionCode =
      metaFromBody.versionCode
        ?: if (compareSemver(versionName, currentVersionName) > 0) {
          currentVersionCode + 1
        } else {
          currentVersionCode
        }
    val minCode = metaFromBody.minSupportedVersion ?: 1
    val isMandatory =
      metaFromBody.mandatory ||
        metaFromBody.importance == UpdateImportance.MANDATORY ||
        (currentVersionCode < minCode)
    val importance =
      when {
        isMandatory -> UpdateImportance.MANDATORY
        metaFromBody.importance == UpdateImportance.IMPORTANT -> UpdateImportance.IMPORTANT
        else -> UpdateImportance.OPTIONAL
      }
    val isNewer = (versionCode > currentVersionCode) || (currentVersionCode < minCode)
    val pkgMismatch =
      metaFromBody.packageId.isNotBlank() && metaFromBody.packageId != expectedPackageId
    val validationError =
      when {
        pkgMismatch ->
          "Release package ID mismatch (${metaFromBody.packageId}). Expected $expectedPackageId."
        isNewer && !hasValidAssetUrl ->
          "Release ${tag.ifBlank { versionName }} is published on GitHub, but no installable .apk asset is attached."
        else -> ""
      }

    return RemoteVersionManifest(
      versionName = versionName,
      versionCode = versionCode,
      minSupportedVersionCode = minCode,
      apkDownloadUrl = resolvedApkUrl,
      releaseNotes = relBody.ifBlank { "Published release $tag" },
      releaseDate = publishedAt.take(10),
      updateAvailable = isNewer && hasValidAssetUrl && !pkgMismatch,
      mandatory = isMandatory,
      importance = importance,
      source = "github_releases",
      releaseTag = tag,
      releaseTitle = relTitle.ifBlank { "AASANI $tag" },
      apkSha256 = resolvedSha,
      apkSizeBytes = resolvedApkSize,
      packageId = metaFromBody.packageId,
      signingSha256 = metaFromBody.signingSha256,
      hasApkAsset = hasValidAssetUrl,
      validationError = validationError,
    )
  }

  private data class ParsedReleaseBodyMeta(
    val versionName: String? = null,
    val versionCode: Int? = null,
    val minSupportedVersion: Int? = null,
    val mandatory: Boolean = false,
    val importance: UpdateImportance = UpdateImportance.OPTIONAL,
    val apkSha256: String = "",
    val packageId: String = "",
    val signingSha256: String = "",
  )

  private fun extractMetadataFromReleaseBody(body: String): ParsedReleaseBodyMeta {
    var vName: String? = null
    var vCode: Int? = null
    var minVer: Int? = null
    var mandatory = false
    var imp = UpdateImportance.OPTIONAL
    var apkSha = ""
    var pkgId = ""
    var signSha = ""

    body.lineSequence().forEach { line ->
      val clean = line.trim().removePrefix("-").removePrefix("*").trim()
      val idx = clean.indexOf(':')
      if (idx > 0) {
        val key = clean.substring(0, idx).trim().lowercase(Locale.US)
        val valStr = clean.substring(idx + 1).trim()
        when (key) {
          "versionname", "version_name" -> {
            val cleanSemver = sanitizeSemverVersionName(valStr, "")
            if (cleanSemver.isNotBlank()) vName = cleanSemver
          }
          "versioncode", "version_code" -> vCode = valStr.toIntOrNull() ?: vCode
          "minimumsupportedversion", "minsupportedversioncode", "min_supported_version" ->
            minVer = valStr.toIntOrNull() ?: minVer
          "mandatory", "mandatoryupdate", "mandatory_update" ->
            mandatory = valStr.equals("true", ignoreCase = true) || valStr == "1"
          "importance", "updatetype", "update_type" ->
            imp =
              when (valStr.lowercase(Locale.US)) {
                "mandatory" -> UpdateImportance.MANDATORY
                "important" -> UpdateImportance.IMPORTANT
                else -> UpdateImportance.OPTIONAL
              }
          "apksha256", "apk_sha256", "sha256" -> {
            val normalized = normalizeSha256Hex(valStr)
            if (normalized.isNotEmpty()) apkSha = normalized
          }
          "packageid", "package_id", "applicationid" -> if (valStr.isNotBlank()) pkgId = valStr
          "signingsha256", "signing_sha256" -> if (valStr.isNotBlank()) signSha = valStr.uppercase(Locale.US)
        }
      }
    }
    return ParsedReleaseBodyMeta(vName, vCode, minVer, mandatory, imp, apkSha, pkgId, signSha)
  }

  private val SEMVER_EXTRACT_REGEX =
    Regex("""(?i)(?:^|[^0-9a-z.])v?(\d+\.\d+(?:\.\d+)?(?:-[0-9a-z-]+(?:\.[0-9a-z-]+)*)?)(?=$|\.(?:apk|zip|json|sha256)\b|[^0-9a-z.-])""")

  fun sanitizeSemverVersionName(raw: String, fallback: String = ""): String {
    val clean = raw.trim()
    if (clean.isEmpty()) return fallback
    val match = SEMVER_EXTRACT_REGEX.find(clean)
    return match?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { fallback }
  }

  fun compareSemver(a: String, b: String): Int {
    val pa = a.split('.', '-', '_').mapNotNull { it.toIntOrNull() }
    val pb = b.split('.', '-', '_').mapNotNull { it.toIntOrNull() }
    val len = maxOf(pa.size, pb.size)
    for (i in 0 until len) {
      val va = pa.getOrElse(i) { 0 }
      val vb = pb.getOrElse(i) { 0 }
      if (va != vb) return va.compareTo(vb)
    }
    return 0
  }

  private fun isValidGitHubSegment(seg: String): Boolean {
    return seg.isNotBlank() && seg.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }
  }

  data class SelectedApkAsset(
    val name: String,
    val url: String,
    val sizeBytes: Long,
    val digestSha256: String,
  )

  fun selectPreferredApkAsset(
    assets: JSONArray?,
    assetPattern: String = ".apk",
  ): SelectedApkAsset? {
    if (assets == null || assets.length() == 0) return null
    val pattern = assetPattern.trim().lowercase(Locale.US)
    val candidates = mutableListOf<Pair<Int, SelectedApkAsset>>()
    for (i in 0 until assets.length()) {
      val asset = assets.optJSONObject(i) ?: continue
      val name = asset.optString("name", "").trim()
      val lower = name.lowercase(Locale.US)
      if (!lower.endsWith(".apk")) continue
      val url = asset.optString("browser_download_url", "").trim()
      if (!isDirectApkAssetUrl(url)) continue
      val size = asset.optLong("size", 0L)
      val digest = normalizeSha256Hex(asset.optString("digest", "").removePrefix("sha256:").trim())

      var score = 0
      if (!lower.contains("unsigned") && !lower.contains("-debug") && !lower.contains("_debug")) {
        score += 100
      }
      if (pattern.isNotEmpty() && pattern != ".apk" && lower.contains(pattern)) {
        score += 50
      }
      if (
        lower == "aasani.apk" ||
          lower == "aasani-latest.apk" ||
          lower.startsWith("aasani_v") ||
          lower.startsWith("aasani-v") ||
          lower == "ilmora.apk" ||
          lower.startsWith("ilmora_v") ||
          lower.startsWith("ilmora-v")
      ) {
        score += 20
      }
      candidates.add(score to SelectedApkAsset(name = name, url = url, sizeBytes = size, digestSha256 = digest))
    }
    return candidates.maxWithOrNull(compareBy<Pair<Int, SelectedApkAsset>> { it.first })?.second
  }

  fun isDirectApkAssetUrl(url: String): Boolean {
    val trimmed = url.trim()
    val clean = trimmed.lowercase(Locale.US)
    if (!clean.startsWith("https://")) return false
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    val path = uri.path?.lowercase(Locale.US).orEmpty()
    if (host.isBlank() || path.isBlank()) return false
    if (
      path.contains("/releases/tag/") ||
        path.contains("/archive/") ||
        path.contains("/blob/") ||
        path.contains("/tree/") ||
        path.endsWith(".zip") ||
        path.endsWith(".tar.gz") ||
        path.endsWith(".tgz") ||
        path.endsWith(".json") ||
        path.endsWith(".sha256") ||
        path.endsWith(".txt") ||
        path.endsWith(".html") ||
        path.endsWith(".htm")
    ) {
      return false
    }
    return path.endsWith(".apk") || clean.contains(".apk?")
  }

  fun normalizeSha256Hex(raw: String): String {
    val clean = raw.trim().removePrefix("sha256:").removePrefix("SHA256:").lowercase(Locale.US)
    return if (clean.length == 64 && clean.all { it in '0'..'9' || it in 'a'..'f' }) clean else ""
  }

  fun extractSha256FromChecksumText(raw: String, preferredFileName: String = ""): String {
    if (raw.isBlank()) return ""
    val cleanPreferred = preferredFileName.trim().lowercase(Locale.US)
    val lines = raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val hexLineRegex = Regex("^([a-fA-F0-9]{64})(?:\\s+\\*?(.+))?$")
    if (cleanPreferred.isNotEmpty()) {
      for (line in lines) {
        val m = hexLineRegex.matchEntire(line) ?: continue
        val filePart = (m.groupValues.getOrNull(2) ?: "").trim().lowercase(Locale.US)
        if (filePart == cleanPreferred || filePart.endsWith("/$cleanPreferred")) {
          return m.groupValues[1].lowercase(Locale.US)
        }
      }
    }
    for (line in lines) {
      val m = hexLineRegex.matchEntire(line) ?: continue
      val filePart = (m.groupValues.getOrNull(2) ?: "").trim().lowercase(Locale.US)
      if (filePart.endsWith(".apk")) {
        return m.groupValues[1].lowercase(Locale.US)
      }
    }
    for (line in lines) {
      val m = hexLineRegex.matchEntire(line)
      if (m != null) return m.groupValues[1].lowercase(Locale.US)
    }
    val anyHex = Regex("\\b([a-fA-F0-9]{64})\\b").find(raw)
    return anyHex?.groupValues?.getOrNull(1)?.lowercase(Locale.US).orEmpty()
  }

  fun computeFileSha256Hex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    FileInputStream(file).use { fis ->
      val buf = ByteArray(16 * 1024)
      while (true) {
        val read = fis.read(buf)
        if (read <= 0) break
        md.update(buf, 0, read)
      }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
  }

  fun getUpdateCacheFiles(updatesDir: File, expectedMinVersionCode: Int): UpdateCacheFiles {
    val versionTag = "v${expectedMinVersionCode.coerceAtLeast(1)}"
    return UpdateCacheFiles(
      partFile = File(updatesDir, "ilmora_update_${versionTag}.apk.part"),
      etagFile = File(updatesDir, "ilmora_update_${versionTag}.etag"),
      apkFile = File(updatesDir, "ilmora_update_${versionTag}.apk"),
    )
  }

  fun cleanupStaleUpdateFiles(updatesDir: File, keepVersionCode: Int) {
    val keepMarker = "_v${keepVersionCode.coerceAtLeast(1)}."
    updatesDir.listFiles()?.forEach { file ->
      if (file.isFile && !file.name.contains(keepMarker)) {
        runCatching { file.delete() }
      }
    }
  }

  private fun getAvailableBytes(dir: File): Long {
    return runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
  }

  private val downloadHttpClient
    get() = IlmoraHttpClient.downloadClient

  private fun sanitizeUrlForLog(rawUrl: String): String {
    return runCatching {
        val u = URI(rawUrl.trim())
        "https://${u.host.orEmpty()}${u.path.orEmpty()}"
      }
      .getOrDefault("invalid-url")
  }

  data class ApkAssetProbeResult(
    val reachable: Boolean,
    val httpCode: Int = 0,
    val finalUrl: String = "",
    val contentType: String = "",
    val contentLength: Long = -1L,
    val errorMessage: String = "",
  )

  private data class GitHubAssetCoordinates(
    val owner: String,
    val repo: String,
    val tag: String,
    val fileName: String,
  )

  private fun parseGitHubAssetCoordinates(apkUrl: String): GitHubAssetCoordinates? {
    val uri = runCatching { URI(apkUrl.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    if (host != "github.com" && host != "www.github.com") return null
    val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
    // /<owner>/<repo>/releases/download/<tag>/<file>
    return if (
      segments.size >= 6 &&
        segments[2].equals("releases", ignoreCase = true) &&
        segments[3].equals("download", ignoreCase = true)
    ) {
      GitHubAssetCoordinates(
        owner = segments[0],
        repo = segments[1],
        tag = segments[4],
        fileName = segments.last(),
      )
    } else null
  }

  private fun isForbiddenHtmlRedirectUrl(rawUrl: String): Boolean {
    val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return true
    if (!uri.scheme.equals("https", ignoreCase = true)) return true
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    val path = uri.path?.lowercase(Locale.US).orEmpty()
    if (host.isBlank()) return true
    return path.contains("/releases/tag/") ||
      path.contains("/login") ||
      path.contains("/session") ||
      path.contains("/archive/") ||
      path.contains("/blob/") ||
      path.contains("/tree/") ||
      path.endsWith(".html") ||
      path.endsWith(".htm")
  }

  private fun parseContentRangeTotalBytes(contentRange: String?): Long {
    if (contentRange.isNullOrBlank()) return -1L
    val slashIdx = contentRange.lastIndexOf('/')
    if (slashIdx < 0) return -1L
    return contentRange.substring(slashIdx + 1).trim().toLongOrNull() ?: -1L
  }

  private fun diagnoseMissingGitHubAsset(
    apkUrl: String,
    ownerHint: String = "",
    repoHint: String = "",
    tagHint: String = "",
  ): String {
    val coords = parseGitHubAssetCoordinates(apkUrl)
    val fileName = coords?.fileName ?: apkUrl.substringAfterLast('/').substringBefore('?')
    if (coords == null) {
      return "Update APK asset ($fileName) was not found on the update server (HTTP 404). Make sure the release APK file is uploaded."
    }
    val owner = coords.owner
    val repo = coords.repo
    val tag = coords.tag.ifBlank { tagHint.trim() }

    if (owner.isBlank() || repo.isBlank() || !isValidGitHubSegment(owner) || !isValidGitHubSegment(repo)) {
      return "Update APK asset ($fileName) was not found on the release server (HTTP 404). Make sure the release APK file is published."
    }

    val repoDetail = diagnoseGitHub404(owner, repo)
    if (tag.isNotBlank()) {
      val tagReq =
        Request.Builder()
          .url("https://api.github.com/repos/$owner/$repo/releases/tags/${Uri.encode(tag)}")
          .header("Accept", "application/vnd.github+json")
          .header("X-GitHub-Api-Version", "2022-11-28")
          .header("User-Agent", IlmoraHttpClient.userAgent)
          .get()
          .build()
      val tagMsg =
        runCatching {
            httpClient.newCall(tagReq).execute().use { r ->
              when {
                r.code == 404 ->
                  "GitHub Release '$tag' ($fileName) does not exist yet on $owner/$repo (HTTP 404). Publish the signed APK release first."
                r.isSuccessful -> {
                  val relObj = JSONObject(r.body?.string().orEmpty().ifBlank { "{}" })
                  val assets = relObj.optJSONArray("assets")
                  val hasApk =
                    (0 until (assets?.length() ?: 0)).any { idx ->
                      assets?.optJSONObject(idx)?.optString("name", "")?.lowercase(Locale.US)?.endsWith(".apk") == true
                    }
                  if (hasApk) {
                    "Release '$tag' exists on GitHub, but APK file '$fileName' was not found (HTTP 404). Check the filename in version.json."
                  } else {
                    "GitHub Release '$tag' is published without an attached .apk asset (HTTP 404)."
                  }
                }
                else -> ""
              }
            }
          }
          .getOrNull()
          .orEmpty()
      if (tagMsg.isNotBlank()) return tagMsg
    }

    return repoDetail
  }

  fun probeApkAssetReachability(
    apkUrl: String,
    owner: String = "",
    repo: String = "",
    releaseTag: String = "",
  ): ApkAssetProbeResult {
    if (!isDirectApkAssetUrl(apkUrl)) {
      return ApkAssetProbeResult(
        reachable = false,
        errorMessage = "Update URL does not point directly to a valid HTTPS .apk release asset.",
      )
    }

    fun executeProbe(useHead: Boolean): ApkAssetProbeResult {
      val builder =
        Request.Builder()
          .url(apkUrl.trim())
          .header("Accept", "application/vnd.android.package-archive, application/octet-stream")
          .header("User-Agent", IlmoraHttpClient.userAgent)
      val req =
        if (useHead) builder.head().build()
        else builder.header("Range", "bytes=0-3").get().build()

      return downloadHttpClient.newCall(req).execute().use { resp ->
        val code = resp.code
        val finalUrl = resp.request.url.toString()
        val ct = resp.header("Content-Type").orEmpty()
        val totalFromRange = parseContentRangeTotalBytes(resp.header("Content-Range"))
        val cl =
          if (totalFromRange > 0L) totalFromRange
          else (resp.body?.contentLength() ?: -1L)

        if (useHead && code == 405) {
          return@use ApkAssetProbeResult(reachable = false, httpCode = 405)
        }
        if (code == 404) {
          return@use ApkAssetProbeResult(
            reachable = false,
            httpCode = 404,
            finalUrl = finalUrl,
            contentType = ct,
            errorMessage = diagnoseMissingGitHubAsset(apkUrl, owner, repo, releaseTag),
          )
        }
        if (code == 401 || code == 403 || code == 429) {
          return@use ApkAssetProbeResult(
            reachable = false,
            httpCode = code,
            finalUrl = finalUrl,
            contentType = ct,
            errorMessage = IlmoraHttpClient.formatGitHubHttpError(resp),
          )
        }
        if (!resp.isSuccessful) {
          return@use ApkAssetProbeResult(
            reachable = false,
            httpCode = code,
            finalUrl = finalUrl,
            contentType = ct,
            errorMessage = "Release asset server returned HTTP $code.",
          )
        }
        if (isForbiddenHtmlRedirectUrl(finalUrl)) {
          return@use ApkAssetProbeResult(
            reachable = false,
            httpCode = code,
            finalUrl = finalUrl,
            contentType = ct,
            errorMessage = "Release asset URL redirected to a web page instead of a direct APK download.",
          )
        }
        if (IlmoraHttpClient.looksLikeNonBinaryApkContentType(ct)) {
          return@use ApkAssetProbeResult(
            reachable = false,
            httpCode = code,
            finalUrl = finalUrl,
            contentType = ct,
            errorMessage = "Release download link returned non-APK content ($ct) instead of an APK archive.",
          )
        }
        if (!useHead) {
          val headBytes = resp.body?.bytes() ?: ByteArray(0)
          if (IlmoraHttpClient.looksLikeHtmlOrTextErrorPrefix(headBytes, headBytes.size)) {
            return@use ApkAssetProbeResult(
              reachable = false,
              httpCode = code,
              finalUrl = finalUrl,
              contentType = ct,
              errorMessage = "Release download link returned an HTML/text error page instead of an APK package.",
            )
          }
          if (headBytes.size >= 4 && !IlmoraHttpClient.isApkZipMagic(headBytes, headBytes.size)) {
            return@use ApkAssetProbeResult(
              reachable = false,
              httpCode = code,
              finalUrl = finalUrl,
              contentType = ct,
              errorMessage = "Remote release file does not have a valid Android APK header.",
            )
          }
        }
        if (cl in 0L until 100_000L) {
          return@use ApkAssetProbeResult(
            reachable = false,
            httpCode = code,
            finalUrl = finalUrl,
            contentType = ct,
            contentLength = cl,
            errorMessage = "Remote release file is too small ($cl bytes) to be a valid APK.",
          )
        }
        ApkAssetProbeResult(
          reachable = true,
          httpCode = code,
          finalUrl = finalUrl,
          contentType = ct,
          contentLength = cl,
        )
      }
    }

    return runCatching {
        val headRes = executeProbe(useHead = true)
        if (headRes.httpCode == 405) executeProbe(useHead = false) else headRes
      }
      .getOrElse { err ->
        ApkAssetProbeResult(
          reachable = false,
          errorMessage = toUserFriendlyErrorMessage(err, isVerification = false),
        )
      }
  }

  fun toUserFriendlyErrorMessage(err: Throwable, isVerification: Boolean): String {
    val raw = err.message?.trim().orEmpty()
    val low = raw.lowercase(Locale.US)
    val sanitizedRaw =
      raw
        .replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), "release server")
        .replace(Regex("\\b[0-9a-fA-F]{64}\\b"), "checksum")
        .replace(Regex("com\\.aistudio\\.[a-z0-9_.]+", RegexOption.IGNORE_CASE), "installed package")

    if (isVerification || err is ApkVerificationException) {
      return when {
        low.contains("signing certificate") || low.contains("different keystore") || low.contains("release signature") ->
          "Update blocked: the downloaded APK is signed with a different certificate than your installed app."
        low.contains("package id mismatch") ->
          "Update blocked: the downloaded APK belongs to a different app package."
        low.contains("not newer") || low.contains("does not match expected update version") ->
          "Update blocked: the downloaded APK build is not newer than your current version."
        low.contains("sha-256") || low.contains("checksum") ->
          if (low.contains("does not provide") || low.contains("missing")) {
            "Update blocked: this release does not include a valid verification checksum."
          } else {
            "APK integrity check failed: the downloaded file appears corrupted. Tap Retry Download."
          }
        low.contains("not a valid") || low.contains("parse") || low.contains("too small") ->
          "Downloaded file is not a valid Android APK package. Tap Retry Download."
        else -> sanitizedRaw.ifBlank { "Update verification failed. Tap Retry Download to try again." }
      }
    }

    return when {
      low.contains("no internet") || low.contains("unknownhost") || low.contains("unable to resolve host") ->
        "No internet connection. Connect to Wi-Fi or mobile data and tap Retry Download."
      low.contains("timeout") || low.contains("timed out") ->
        "Connection timed out while contacting the release server. Tap Retry Download."
      low.contains("404") || low.contains("does not exist") || low.contains("not found") ->
        "Update APK file was not found on the release server (HTTP 404). The release may not be published yet."
      low.contains("401") || low.contains("403") || low.contains("429") || low.contains("rate limit") ->
        sanitizedRaw.ifBlank { "Release server rejected or rate-limited the download. Try again shortly." }
      low.contains("html") || low.contains("text") || low.contains("non-apk") || low.contains("redirected to a web page") ->
        "Release download link returned an error web page instead of an APK file."
      low.contains("storage") || low.contains("space") ->
        sanitizedRaw
      low.contains("size") || low.contains("interrupted") ->
        sanitizedRaw
      else -> sanitizedRaw.ifBlank { "Download failed due to a network error. Tap Retry Download to try again." }
    }
  }

  suspend fun downloadAndVerifyApk(
    context: Context,
    apkUrl: String,
    expectedMinVersionCode: Int = BuildConfig.VERSION_CODE + 1,
    expectedApkSha256: String = "",
    expectedSigningSha256: String = "",
    expectedSizeBytes: Long = 0L,
    requireTrustedChecksum: Boolean = true,
    onPhaseChanged: (DownloadPhase) -> Unit = {},
    onProgress: (Int) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      downloadMutex.withLock {
        try {
          onPhaseChanged(DownloadPhase.STARTING_DOWNLOAD)
          require(isDirectApkAssetUrl(apkUrl)) {
            "Update URL must point directly to a verified HTTPS .apk asset."
          }
          val cleanExpectedSha = normalizeSha256Hex(expectedApkSha256)
          if (requireTrustedChecksum && cleanExpectedSha.isEmpty()) {
            throw ApkVerificationException(
              "This release does not provide a trusted SHA-256 checksum. Installation blocked to protect your device."
            )
          }
          if (!ConnectivityObserver(context).isCurrentlyOnline()) {
            error("No internet connection. Connect to Wi-Fi or mobile data to download the update.")
          }

          val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
          cleanupStaleUpdateFiles(updatesDir, expectedMinVersionCode)
          val cacheFiles = getUpdateCacheFiles(updatesDir, expectedMinVersionCode)
          val partFile = cacheFiles.partFile
          val etagFile = cacheFiles.etagFile
          val apkFile = cacheFiles.apkFile

          val minRequiredBytes =
            if (expectedSizeBytes > 0L) expectedSizeBytes + 20L * 1024L * 1024L
            else 40L * 1024L * 1024L
          val availBefore = getAvailableBytes(updatesDir)
          if (availBefore < minRequiredBytes) {
            error(
              "Insufficient free storage space (${availBefore / (1024L * 1024L)} MB available). Free up space and retry."
            )
          }

          var downloaded = 0L
          var completedTransfer = false

          for (attempt in 0..1) {
            currentCoroutineContext().ensureActive()
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val storedEtag = if (etagFile.exists()) etagFile.readText().trim() else ""
            val canAttemptResume = attempt == 0 && existingBytes > 0L && storedEtag.isNotBlank()
            if (!canAttemptResume) {
              if (partFile.exists()) partFile.delete()
              if (etagFile.exists()) etagFile.delete()
            }

            val reqBuilder =
              Request.Builder()
                .url(apkUrl.trim())
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream")
                .header("User-Agent", IlmoraHttpClient.userAgent)
                .get()
            if (canAttemptResume) {
              reqBuilder.header("Range", "bytes=$existingBytes-")
              reqBuilder.header("If-Range", storedEtag)
            }

            var shouldRetryFresh = false
            downloadHttpClient.newCall(reqBuilder.build()).execute().use { response ->
              if (response.code == 416) {
                partFile.delete()
                etagFile.delete()
                if (attempt == 0) {
                  shouldRetryFresh = true
                  return@use
                }
                error("Download offset expired on release server. Tap Retry Download to restart cleanly.")
              }
              if (response.code == 401 || response.code == 403 || response.code == 429) {
                error(IlmoraHttpClient.formatGitHubHttpError(response))
              }
              if (response.code == 404) {
                partFile.delete()
                etagFile.delete()
                error(diagnoseMissingGitHubAsset(apkUrl))
              }
              if (!response.isSuccessful) {
                error("APK download failed with HTTP ${response.code}.")
              }

              val finalUrl = response.request.url.toString()
              if (isForbiddenHtmlRedirectUrl(finalUrl)) {
                partFile.delete()
                etagFile.delete()
                error("Release download URL redirected to a web page instead of an APK file.")
              }

              val contentType = response.header("Content-Type")?.lowercase(Locale.US).orEmpty()
              if (IlmoraHttpClient.looksLikeNonBinaryApkContentType(contentType)) {
                partFile.delete()
                etagFile.delete()
                error("Release download endpoint returned an HTML/text page ($contentType) instead of an APK file.")
              }

              val rawAppendMode = response.code == 206 && canAttemptResume
              val contentRange = response.header("Content-Range")?.trim().orEmpty()
              if (rawAppendMode && contentRange.isNotBlank() && !contentRange.startsWith("bytes $existingBytes-", ignoreCase = true)) {
                partFile.delete()
                etagFile.delete()
                if (attempt == 0) {
                  shouldRetryFresh = true
                  return@use
                }
                error("Server returned mismatched Content-Range while resuming download.")
              }
              val appendMode = rawAppendMode

              val body = response.body ?: error("Empty APK download response.")
              val contentLen = body.contentLength()
              val resolvedExpectedTotal =
                when {
                  appendMode && contentLen > 0L -> existingBytes + contentLen
                  contentLen > 0L -> contentLen
                  expectedSizeBytes > 0L -> expectedSizeBytes
                  else -> -1L
                }
              downloaded = if (appendMode) existingBytes else 0L

              val remainingToWrite =
                if (resolvedExpectedTotal > 0L) (resolvedExpectedTotal - downloaded).coerceAtLeast(0L) else 0L
              if (remainingToWrite > 0L) {
                val availNow = getAvailableBytes(updatesDir)
                if (availNow < remainingToWrite + 10L * 1024L * 1024L) {
                  error("Insufficient free storage to complete APK download.")
                }
              }

              if (!appendMode && partFile.exists()) {
                partFile.delete()
              }
              val respEtag = response.header("ETag")?.trim().orEmpty()
              if (respEtag.isNotBlank()) {
                runCatching { etagFile.writeText(respEtag) }
              }

              onPhaseChanged(DownloadPhase.DOWNLOADING)
              body.byteStream().use { input ->
                FileOutputStream(partFile, appendMode).use { output ->
                  val buffer = ByteArray(16 * 1024)
                  var lastPct = -1
                  var checkedHeader = appendMode

                  if (!checkedHeader) {
                    val headerBuf = ByteArray(256)
                    var headFilled = 0
                    while (headFilled < 4) {
                      currentCoroutineContext().ensureActive()
                      val n = input.read(headerBuf, headFilled, headerBuf.size - headFilled)
                      if (n <= 0) break
                      headFilled += n
                    }
                    if (headFilled == 0) {
                      partFile.delete()
                      etagFile.delete()
                      error("Release download returned an empty file.")
                    }
                    if (IlmoraHttpClient.looksLikeHtmlOrTextErrorPrefix(headerBuf, headFilled)) {
                      partFile.delete()
                      etagFile.delete()
                      error("Release download endpoint returned an HTML/text error page instead of an APK package.")
                    }
                    if (!IlmoraHttpClient.isApkZipMagic(headerBuf, headFilled)) {
                      partFile.delete()
                      etagFile.delete()
                      throw ApkVerificationException("Downloaded response is not a valid Android APK archive.")
                    }
                    checkedHeader = true
                    output.write(headerBuf, 0, headFilled)
                    downloaded += headFilled
                    if (resolvedExpectedTotal > 0L) {
                      val pct = ((downloaded * 100L) / resolvedExpectedTotal).toInt().coerceIn(0, 100)
                      lastPct = pct
                      onProgress(pct)
                    }
                  }

                  while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (resolvedExpectedTotal > 0L) {
                      val pct = ((downloaded * 100L) / resolvedExpectedTotal).toInt().coerceIn(0, 100)
                      if (pct != lastPct) {
                        lastPct = pct
                        onProgress(pct)
                      }
                    }
                  }
                  output.fd.sync()
                }
              }

              if (contentLen > 0L) {
                val expectedEnd = if (appendMode) existingBytes + contentLen else contentLen
                if (downloaded != expectedEnd) {
                  error("Download interrupted ($downloaded of $expectedEnd bytes). Tap Retry Download to resume.")
                }
              }
              if (downloaded < 100_000L) {
                partFile.delete()
                etagFile.delete()
                throw ApkVerificationException("Downloaded file is too small ($downloaded bytes) to be a valid APK.")
              }
              if (expectedSizeBytes > 0L && downloaded != expectedSizeBytes) {
                partFile.delete()
                etagFile.delete()
                error("Downloaded APK size ($downloaded bytes) does not match manifest size ($expectedSizeBytes bytes).")
              }
              completedTransfer = true
            }

            if (completedTransfer) break
            if (!shouldRetryFresh) break
          }

          if (!completedTransfer) {
            error("APK download did not complete cleanly. Tap Retry Download to try again.")
          }

          currentCoroutineContext().ensureActive()
          onPhaseChanged(DownloadPhase.DOWNLOAD_COMPLETED)
          if (apkFile.exists()) apkFile.delete()
          if (!partFile.renameTo(apkFile)) {
            partFile.copyTo(apkFile, overwrite = true)
            partFile.delete()
          }
          etagFile.delete()

          onPhaseChanged(DownloadPhase.VERIFICATION_IN_PROGRESS)
          verifyDownloadedApkCompatibility(
            context = context,
            apkFile = apkFile,
            expectedMinVersionCode = expectedMinVersionCode,
            expectedApkSha256 = cleanExpectedSha,
            expectedSigningSha256 = expectedSigningSha256,
            requireSha256 = requireTrustedChecksum,
          )
          onPhaseChanged(DownloadPhase.READY_TO_INSTALL)
          Result.success(apkFile)
        } catch (ce: CancellationException) {
          throw ce
        } catch (ve: ApkVerificationException) {
          Log.e("UpdateManager", "APK verification failed for ${sanitizeUrlForLog(apkUrl)}: ${ve.message}", ve)
          onPhaseChanged(DownloadPhase.VERIFICATION_FAILED)
          Result.failure(ve)
        } catch (t: Throwable) {
          Log.e("UpdateManager", "APK download failed for ${sanitizeUrlForLog(apkUrl)}: ${t.message}", t)
          onPhaseChanged(DownloadPhase.DOWNLOAD_FAILED)
          Result.failure(t)
        }
      }
    }

  fun verifyDownloadedApkCompatibility(
    context: Context,
    apkFile: File,
    expectedMinVersionCode: Int = BuildConfig.VERSION_CODE + 1,
    expectedApkSha256: String = "",
    expectedSigningSha256: String = "",
    requireSha256: Boolean = false,
  ) {
    if (!apkFile.exists() || apkFile.length() < 100_000L) {
      throw ApkVerificationException("Downloaded file is too small or missing to be a valid ILMORA APK.")
    }

    val magic = ByteArray(4)
    FileInputStream(apkFile).use { fis ->
      if (fis.read(magic) != 4 || magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
        apkFile.delete()
        throw ApkVerificationException("Downloaded file is not a valid APK archive.")
      }
    }

    val cleanExpectedSha = normalizeSha256Hex(expectedApkSha256)
    if (requireSha256 && cleanExpectedSha.isEmpty()) {
      apkFile.delete()
      throw ApkVerificationException("Missing published SHA-256 checksum. Installation aborted for security.")
    }
    if (cleanExpectedSha.isNotEmpty()) {
      val actualSha = computeFileSha256Hex(apkFile)
      if (!actualSha.equals(cleanExpectedSha, ignoreCase = true)) {
        apkFile.delete()
        throw ApkVerificationException("APK SHA-256 checksum verification failed. File may be corrupted or tampered with.")
      }
    }

    val pm = context.packageManager
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
      } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
      }

    val archiveInfo =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
      } ?: run {
        apkFile.delete()
        throw ApkVerificationException("Android could not parse the downloaded APK package manifest.")
      }

    if (archiveInfo.packageName != context.packageName) {
      apkFile.delete()
      throw ApkVerificationException(
        "Package ID mismatch (${archiveInfo.packageName}). Update aborted because it does not match ${context.packageName}."
      )
    }

    val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
    val installedVersionCode = getInstalledVersionCode(context)
    if (archiveVersionCode <= installedVersionCode) {
      apkFile.delete()
      throw ApkVerificationException(
        "Downloaded APK version code ($archiveVersionCode) is not newer than installed build ($installedVersionCode)."
      )
    }
    if (archiveVersionCode < expectedMinVersionCode) {
      apkFile.delete()
      throw ApkVerificationException(
        "Downloaded APK version code ($archiveVersionCode) does not match expected update version ($expectedMinVersionCode)."
      )
    }

    val installedCerts = getInstalledSigningSha256List(context)
    val archiveCerts = extractSigningSha256List(archiveInfo)
    val cleanExpectedSign = expectedSigningSha256.trim().replace(":", "").lowercase(Locale.US)
    if (cleanExpectedSign.length == 64 && archiveCerts.isNotEmpty()) {
      val matchesExpected =
        archiveCerts.any { it.replace(":", "").lowercase(Locale.US) == cleanExpectedSign }
      if (!matchesExpected) {
        apkFile.delete()
        throw ApkVerificationException("Signing certificate does not match published ILMORA release signature.")
      }
    }
    if (installedCerts.isNotEmpty()) {
      if (archiveCerts.isEmpty() || installedCerts.intersect(archiveCerts.toSet()).isEmpty()) {
        apkFile.delete()
        throw ApkVerificationException(
          "Signing certificate mismatch. The downloaded APK is signed with a different keystore than your installed ILMORA app and cannot install as an update."
        )
      }
    }
  }

  fun canInstallPackages(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      context.packageManager.canRequestPackageInstalls()
    } else {
      true
    }
  }

  fun createUnknownSourcesSettingsIntent(context: Context): Intent {
    return Intent(
      Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
      Uri.parse("package:${context.packageName}"),
    )
  }

  fun createApkInstallerIntent(context: Context, apkFile: File): Intent {
    val contentUri =
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(contentUri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      putExtra(Intent.EXTRA_RETURN_RESULT, true)
    }
  }

  fun launchApkInstallerWithPermissionCheck(
    context: Context,
    apkFile: File,
  ): ApkInstallLaunchResult {
    if (!canInstallPackages(context)) {
      context.startActivity(
        createUnknownSourcesSettingsIntent(context).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      )
      return ApkInstallLaunchResult.PermissionRequired(apkFile)
    }

    context.startActivity(
      createApkInstallerIntent(context, apkFile).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    )
    return ApkInstallLaunchResult.InstallerLaunched
  }

  fun getInstalledVersionCode(context: Context): Long {
    val pkg =
      runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
              context.packageName,
              PackageManager.PackageInfoFlags.of(0L),
            )
          } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
          }
        }
        .getOrNull()
    return if (pkg != null) PackageInfoCompat.getLongVersionCode(pkg)
    else BuildConfig.VERSION_CODE.toLong()
  }

  fun getInstalledVersionName(context: Context): String {
    val pkg =
      runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
              context.packageName,
              PackageManager.PackageInfoFlags.of(0L),
            )
          } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
          }
        }
        .getOrNull()
    return pkg?.versionName?.trim()?.takeIf { it.isNotEmpty() } ?: BuildConfig.VERSION_NAME
  }

  fun getInstalledSigningSha256List(context: Context): List<String> {
    val pm = context.packageManager
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
      } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
      }
    val pkgInfo =
      runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
          } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, flags)
          }
        }
        .getOrNull() ?: return emptyList()
    return extractSigningSha256List(pkgInfo)
  }

  @Suppress("DEPRECATION")
  fun extractSigningSha256List(pkgInfo: PackageInfo): List<String> {
    val sigs: Array<Signature>? =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val si = pkgInfo.signingInfo
        when {
          si == null -> null
          si.hasMultipleSigners() -> si.apkContentsSigners
          else -> si.signingCertificateHistory
        }
      } else {
        pkgInfo.signatures
      }
    if (sigs.isNullOrEmpty()) return emptyList()
    val md = MessageDigest.getInstance("SHA-256")
    return sigs.map { sig ->
      md.digest(sig.toByteArray()).joinToString(":") { b -> "%02X".format(b) }
    }
  }
}

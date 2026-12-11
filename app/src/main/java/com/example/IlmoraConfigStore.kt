package com.example

import android.content.Context
import org.json.JSONObject
import java.net.URI
import java.util.Locale

data class IlmoraNativeConfig(
  val updateManifestUrl: String = IlmoraConfigStore.DEFAULT_MANIFEST_URL,
  val githubOwner: String = IlmoraConfigStore.DEFAULT_GITHUB_OWNER,
  val githubRepo: String = IlmoraConfigStore.DEFAULT_GITHUB_REPO,
  val githubAssetPattern: String = IlmoraConfigStore.DEFAULT_GITHUB_ASSET_PATTERN,
  val autoUpdateEnabled: Boolean = true,
  val otpWebhookUrl: String = "",
  val mapsApiKey: String = "",
  val syncEndpointUrl: String = "",
  val backendBaseUrl: String = IlmoraConfigStore.DEFAULT_BACKEND_URL,
  val remindLaterHours: Int = IlmoraConfigStore.DEFAULT_REMIND_LATER_HOURS,
  val shareVersionTelemetry: Boolean = false,
  val backendBaseUrlOverride: String = "",
  val updateManifestUrlOverride: String = "",
)

data class RiderLivePing(
  val riderUsername: String,
  val riderName: String,
  val lat: Double,
  val lng: Double,
  val accuracyMeters: Float,
  val updatedAtIso: String,
  val onDuty: Boolean,
)

object IlmoraConfigStore {
  // =========================================================================
  // OFFICIAL ILMORA GITHUB REPOSITORY & SECURE BACKEND CONFIGURATION
  // Single source of truth: default backend URL comes from Gradle BuildConfig.
  // Settings field acts strictly as an optional override when non-empty.
  // Never embed private GitHub Personal Access Tokens or Admin backend secrets
  // inside the Android APK. Authenticated writes go exclusively via HTTPS backend.
  // =========================================================================
  const val DEFAULT_GITHUB_OWNER = "howiearn53-cyber"
  const val DEFAULT_GITHUB_REPO = "ILMORA-Technology-s"
  const val DEFAULT_GITHUB_ASSET_PATTERN = ".apk"
  const val DEFAULT_GITHUB_BRANCH = "main"
  const val APPROVED_RELEASE_SIGNING_SHA256 =
    "53:CB:52:3F:B1:66:E4:3B:4F:21:CA:CB:1F:26:09:A0:11:7F:3A:EA:33:07:6D:78:D8:4D:47:8F:F8:55:FF:83"
  val DEFAULT_MANIFEST_URL: String
    get() = normalizeManifestUrl(BuildConfig.ILMORA_UPDATE_MANIFEST_URL)
  const val DEFAULT_STABLE_MANIFEST_PATH = "APK/version.json"
  val DEFAULT_BACKEND_URL: String
    get() = normalizeBackendApiBaseUrl(BuildConfig.ILMORA_BACKEND_BASE_URL)
  const val DEFAULT_REMIND_LATER_HOURS = 24

  private val NON_API_WEB_HOSTS =
    setOf(
      "github.com",
      "www.github.com",
      "gist.github.com",
      "raw.githubusercontent.com",
      "objects.githubusercontent.com",
      "api.github.com",
    )

  fun validateBackendApiBaseUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim().trimEnd('/')
    if (trimmed.isEmpty()) return ""
    require(trimmed.startsWith("https://", ignoreCase = true)) {
      "HTTPS Secure Backend API Base URL must start with https:// (for example: https://api.ilmora.pk)."
    }
    require(!trimmed.any { it.isWhitespace() }) {
      "Backend API Base URL must not contain spaces."
    }
    val uri =
      runCatching { URI(trimmed) }.getOrNull()
        ?: throw IllegalArgumentException("Invalid Backend API Base URL format.")
    val host = uri.host?.trim()?.lowercase(Locale.US).orEmpty()
    require(host.isNotEmpty() && uri.userInfo.isNullOrEmpty()) {
      "Backend API Base URL must include a valid HTTPS host name."
    }
    require(uri.rawQuery == null && uri.rawFragment == null) {
      "Backend API Base URL must be a base server URL without query parameters or # fragments."
    }
    val pathLow = uri.path?.lowercase(Locale.US).orEmpty()
    require(host !in NON_API_WEB_HOSTS) {
      "Invalid Backend API Base URL: '$host' is a repository/web host, not an ILMORA backend API server."
    }
    require(
      !pathLow.endsWith(".html") &&
        !pathLow.endsWith(".htm") &&
        !pathLow.endsWith(".php") &&
        !pathLow.endsWith(".aspx") &&
        !pathLow.contains("/releases/") &&
        !pathLow.contains("/blob/") &&
        !pathLow.contains("/tree/")
    ) {
      "Invalid Backend API Base URL: web page URLs cannot be used as an API server."
    }
    return trimmed
  }

  fun normalizeBackendApiBaseUrl(rawUrl: String): String {
    return runCatching { validateBackendApiBaseUrl(rawUrl) }.getOrDefault("")
  }

  private val PRIVATE_OFFICIAL_GITHUB_URL_REGEX =
    Regex(
      "^https://(?:raw\\.githubusercontent\\.com|github\\.com)/howiearn53-cyber/(?:ILMORA-Technology-s|ILMORA-Technology|ilmora-technologies)(?:/|$)",
      RegexOption.IGNORE_CASE,
    )

  fun validateManifestUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    require(trimmed.startsWith("https://", ignoreCase = true)) {
      "Version Manifest URL must use HTTPS."
    }
    require(!trimmed.any { it.isWhitespace() }) {
      "Version Manifest URL must not contain spaces."
    }
    val uri =
      runCatching { URI(trimmed) }.getOrNull()
        ?: throw IllegalArgumentException("Invalid Version Manifest URL format.")
    val host = uri.host?.trim()?.lowercase(Locale.US).orEmpty()
    require(host.isNotEmpty() && uri.userInfo.isNullOrEmpty()) {
      "Version Manifest URL must include a valid HTTPS host."
    }
    val pathLow = uri.path?.lowercase(Locale.US).orEmpty()
    require(!pathLow.endsWith(".html") && !pathLow.endsWith(".htm") && !pathLow.endsWith(".php")) {
      "Version Manifest URL points to an HTML web page instead of a JSON manifest."
    }
    require(!PRIVATE_OFFICIAL_GITHUB_URL_REGEX.containsMatchIn(trimmed)) {
      "Repository howiearn53-cyber/ILMORA-Technology-s is private. Configure your public Cloudflare R2 manifest URL (e.g. https://<your-r2-domain>/aasani/manifest.json)."
    }
    if (host == "github.com" || host == "www.github.com" || host == "gist.github.com") {
      val isDirectReleaseJson =
        (pathLow.contains("/releases/download/") || pathLow.contains("/releases/latest/download/")) &&
          pathLow.endsWith(".json")
      require(isDirectReleaseJson) {
        "GitHub web page URLs return HTML instead of JSON. Point to your public Cloudflare R2 manifest URL (https://<your-r2-domain>/aasani/manifest.json)."
      }
    }
    return trimmed
  }

  fun normalizeManifestUrl(rawUrl: String): String {
    return runCatching { validateManifestUrl(rawUrl) }.getOrDefault("")
  }

  private const val AUTO_UPDATE_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

  private const val PREFS_NAME = "ilmora_native_config_v1"
  private const val KEY_UPDATE_URL = "update_manifest_url"
  private const val KEY_GH_OWNER = "github_owner"
  private const val KEY_GH_REPO = "github_repo"
  private const val KEY_GH_ASSET = "github_asset_pattern"
  private const val KEY_AUTO_UPDATE = "auto_update_enabled"
  private const val KEY_LAST_UPDATE_CHECK_MS = "last_auto_update_check_ms"
  private const val KEY_DISMISSED_OPTIONAL_CODE = "dismissed_optional_version_code"
  private const val KEY_DISMISSED_OPTIONAL_AT_MS = "dismissed_optional_at_ms"
  private const val KEY_LAST_NOTIFIED_VERSION_CODE = "last_notified_version_code"
  private const val KEY_REMIND_LATER_HOURS = "remind_later_hours"
  private const val KEY_SHARE_TELEMETRY = "share_version_telemetry"
  private const val KEY_BACKEND_URL = "backend_base_url"
  private const val KEY_OTP_URL = "otp_webhook_url"
  private const val KEY_MAPS_KEY = "maps_api_key"
  private const val KEY_SYNC_URL = "sync_endpoint_url"
  private const val KEY_CACHED_MANIFEST_JSON = "cached_version_manifest_json"
  private const val KEY_CACHED_MANIFEST_AT_MS = "cached_version_manifest_at_ms"

  private const val KEY_RIDER_ON_DUTY = "rider_on_duty"
  private const val KEY_RIDER_USER = "rider_user"
  private const val KEY_RIDER_NAME = "rider_name"
  private const val KEY_RIDER_LAT = "rider_lat"
  private const val KEY_RIDER_LNG = "rider_lng"
  private const val KEY_RIDER_ACC = "rider_acc"
  private const val KEY_RIDER_AT = "rider_at"

  fun loadConfig(context: Context): IlmoraNativeConfig {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val owner =
      (prefs.getString(KEY_GH_OWNER, DEFAULT_GITHUB_OWNER) ?: DEFAULT_GITHUB_OWNER)
        .ifBlank { DEFAULT_GITHUB_OWNER }
    val rawRepo =
      (prefs.getString(KEY_GH_REPO, DEFAULT_GITHUB_REPO) ?: DEFAULT_GITHUB_REPO)
        .ifBlank { DEFAULT_GITHUB_REPO }
    val repo =
      if (
        owner.equals(DEFAULT_GITHUB_OWNER, ignoreCase = true) &&
          !rawRepo.equals(DEFAULT_GITHUB_REPO, ignoreCase = true) &&
          (rawRepo.equals("ILMORA-Technology", ignoreCase = true) ||
            rawRepo.equals("ilmora-technologies", ignoreCase = true))
      ) {
        prefs.edit().putString(KEY_GH_REPO, DEFAULT_GITHUB_REPO).apply()
        DEFAULT_GITHUB_REPO
      } else {
        rawRepo
      }
    val rawManifestOverride = (prefs.getString(KEY_UPDATE_URL, "") ?: "").trim()
    val validManifestOverride = normalizeManifestUrl(rawManifestOverride)
    val effectiveManifestOverride =
      if (rawManifestOverride.isNotEmpty() && validManifestOverride.isEmpty()) {
        // Purge previously auto-seeded or private raw.githubusercontent.com / invalid URLs cleanly
        prefs.edit().remove(KEY_UPDATE_URL).apply()
        ""
      } else if (validManifestOverride.isNotEmpty() && validManifestOverride == DEFAULT_MANIFEST_URL) {
        prefs.edit().remove(KEY_UPDATE_URL).apply()
        ""
      } else {
        validManifestOverride
      }
    val rawBackendOverride = (prefs.getString(KEY_BACKEND_URL, "") ?: "").trim().trimEnd('/')
    val validBackendOverride = normalizeBackendApiBaseUrl(rawBackendOverride)
    val effectiveOverride =
      if (rawBackendOverride.isNotEmpty() && validBackendOverride.isEmpty()) {
        // Clear previously stored non-API / HTML URLs (e.g., https://github.com/...)
        prefs.edit().remove(KEY_BACKEND_URL).apply()
        ""
      } else if (validBackendOverride.isNotEmpty() && validBackendOverride == DEFAULT_BACKEND_URL) {
        // Do not shadow BuildConfig default with an identical stored value
        prefs.edit().remove(KEY_BACKEND_URL).apply()
        ""
      } else {
        validBackendOverride
      }
    return IlmoraNativeConfig(
      updateManifestUrl = effectiveManifestOverride.ifBlank { DEFAULT_MANIFEST_URL },
      githubOwner = owner,
      githubRepo = repo,
      githubAssetPattern =
        (prefs.getString(KEY_GH_ASSET, DEFAULT_GITHUB_ASSET_PATTERN) ?: DEFAULT_GITHUB_ASSET_PATTERN)
          .ifBlank { DEFAULT_GITHUB_ASSET_PATTERN },
      autoUpdateEnabled = prefs.getBoolean(KEY_AUTO_UPDATE, true),
      otpWebhookUrl = prefs.getString(KEY_OTP_URL, "") ?: "",
      mapsApiKey = prefs.getString(KEY_MAPS_KEY, "") ?: "",
      syncEndpointUrl = prefs.getString(KEY_SYNC_URL, "") ?: "",
      backendBaseUrl = effectiveOverride.ifBlank { DEFAULT_BACKEND_URL },
      remindLaterHours =
        prefs.getInt(KEY_REMIND_LATER_HOURS, DEFAULT_REMIND_LATER_HOURS).coerceIn(1, 720),
      shareVersionTelemetry = prefs.getBoolean(KEY_SHARE_TELEMETRY, false),
      backendBaseUrlOverride = effectiveOverride,
      updateManifestUrlOverride = effectiveManifestOverride,
    )
  }

  fun saveConfig(context: Context, cfg: IlmoraNativeConfig) {
    val candidateManifestOverride =
      cfg.updateManifestUrlOverride.trim().ifBlank { cfg.updateManifestUrl.trim() }
    val normalizedManifestOverride = normalizeManifestUrl(candidateManifestOverride)
    val effectiveManifestToPersist =
      if (normalizedManifestOverride.isEmpty() || normalizedManifestOverride == DEFAULT_MANIFEST_URL) ""
      else normalizedManifestOverride

    val candidateOverride =
      cfg.backendBaseUrlOverride.trim().ifBlank { cfg.backendBaseUrl.trim() }
    val normalizedOverride = normalizeBackendApiBaseUrl(candidateOverride)
    val effectiveOverrideToPersist =
      if (normalizedOverride.isEmpty() || normalizedOverride == DEFAULT_BACKEND_URL) ""
      else normalizedOverride
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      if (effectiveManifestToPersist.isEmpty()) remove(KEY_UPDATE_URL)
      else putString(KEY_UPDATE_URL, effectiveManifestToPersist)
      putString(KEY_GH_OWNER, cfg.githubOwner.trim().ifBlank { DEFAULT_GITHUB_OWNER })
      putString(KEY_GH_REPO, cfg.githubRepo.trim().ifBlank { DEFAULT_GITHUB_REPO })
      putString(
        KEY_GH_ASSET,
        cfg.githubAssetPattern.trim().ifBlank { DEFAULT_GITHUB_ASSET_PATTERN },
      )
      putBoolean(KEY_AUTO_UPDATE, cfg.autoUpdateEnabled)
      putString(KEY_OTP_URL, cfg.otpWebhookUrl.trim())
      putString(KEY_MAPS_KEY, cfg.mapsApiKey.trim())
      putString(KEY_SYNC_URL, cfg.syncEndpointUrl.trim())
      if (effectiveOverrideToPersist.isEmpty()) remove(KEY_BACKEND_URL)
      else putString(KEY_BACKEND_URL, effectiveOverrideToPersist)
      putInt(KEY_REMIND_LATER_HOURS, cfg.remindLaterHours.coerceIn(1, 720))
      putBoolean(KEY_SHARE_TELEMETRY, cfg.shareVersionTelemetry)
      apply()
    }
  }

  fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putBoolean(KEY_AUTO_UPDATE, enabled)
      apply()
    }
  }

  fun isOfficialPrivateRepo(owner: String, repo: String): Boolean {
    return owner.trim().equals(DEFAULT_GITHUB_OWNER, ignoreCase = true) &&
      repo.trim().equals(DEFAULT_GITHUB_REPO, ignoreCase = true)
  }

  fun isUpdateSourceConfigured(cfg: IlmoraNativeConfig): Boolean {
    val hasManifest = normalizeManifestUrl(cfg.updateManifestUrl).isNotEmpty()
    val hasBackend = normalizeBackendApiBaseUrl(cfg.backendBaseUrl).isNotEmpty()
    val hasCustomPublicGitHub =
      cfg.githubOwner.isNotBlank() &&
        cfg.githubRepo.isNotBlank() &&
        !isOfficialPrivateRepo(cfg.githubOwner, cfg.githubRepo)
    return hasManifest || hasBackend || hasCustomPublicGitHub
  }

  fun shouldRunAutoUpdateCheck(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
    toleranceMs: Long = 0L,
  ): Boolean {
    val cfg = loadConfig(context)
    if (!cfg.autoUpdateEnabled || !isUpdateSourceConfigured(cfg)) return false
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val lastCheck = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
    val effectiveInterval = (AUTO_UPDATE_INTERVAL_MS - toleranceMs).coerceAtLeast(60_000L)
    return (nowMs - lastCheck) >= effectiveInterval
  }

  fun recordUpdateCheckTimestamp(
    context: Context,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putLong(KEY_LAST_UPDATE_CHECK_MS, nowMs)
      apply()
    }
  }

  fun getLastUpdateCheckMs(context: Context): Long {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
  }

  fun markOptionalVersionDismissed(
    context: Context,
    versionCode: Int,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putInt(KEY_DISMISSED_OPTIONAL_CODE, versionCode)
      putLong(KEY_DISMISSED_OPTIONAL_AT_MS, nowMs)
      apply()
    }
  }

  fun getDismissedOptionalVersionCode(context: Context): Int {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_DISMISSED_OPTIONAL_CODE, 0)
  }

  fun isReminderSuppressed(
    context: Context,
    versionCode: Int,
    nowMs: Long = System.currentTimeMillis(),
  ): Boolean {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val dismissedCode = prefs.getInt(KEY_DISMISSED_OPTIONAL_CODE, 0)
    if (dismissedCode != versionCode || versionCode <= 0) return false
    val dismissedAt = prefs.getLong(KEY_DISMISSED_OPTIONAL_AT_MS, 0L)
    if (dismissedAt <= 0L) return true
    val hours = prefs.getInt(KEY_REMIND_LATER_HOURS, DEFAULT_REMIND_LATER_HOURS).coerceIn(1, 720)
    return (nowMs - dismissedAt) < hours.toLong() * 3600_000L
  }

  fun getLastNotifiedVersionCode(context: Context): Int {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getInt(KEY_LAST_NOTIFIED_VERSION_CODE, 0)
  }

  fun markVersionNotified(context: Context, versionCode: Int) {
    if (versionCode <= 0) return
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putInt(KEY_LAST_NOTIFIED_VERSION_CODE, versionCode)
      apply()
    }
  }

  fun shouldNotifyVersion(context: Context, versionCode: Int): Boolean {
    return versionCode > 0 && getLastNotifiedVersionCode(context) != versionCode
  }

  fun buildPrimaryManifestUrl(
    owner: String = DEFAULT_GITHUB_OWNER,
    repo: String = DEFAULT_GITHUB_REPO,
    branch: String = DEFAULT_GITHUB_BRANCH,
  ): String {
    val cleanOwner = owner.trim().ifBlank { DEFAULT_GITHUB_OWNER }
    val cleanRepo = repo.trim().ifBlank { DEFAULT_GITHUB_REPO }
    val cleanBranch = branch.trim().ifBlank { DEFAULT_GITHUB_BRANCH }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$cleanBranch/version-manifest.json"
  }

  fun buildStableMetadataUrl(owner: String, repo: String): String {
    val cleanOwner = owner.trim().ifBlank { DEFAULT_GITHUB_OWNER }
    val cleanRepo = repo.trim().ifBlank { DEFAULT_GITHUB_REPO }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$DEFAULT_GITHUB_BRANCH/$DEFAULT_STABLE_MANIFEST_PATH"
  }

  fun buildRepoReleaseMetadataUrl(owner: String, repo: String): String {
    val cleanOwner = owner.trim().ifBlank { DEFAULT_GITHUB_OWNER }
    val cleanRepo = repo.trim().ifBlank { DEFAULT_GITHUB_REPO }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$DEFAULT_GITHUB_BRANCH/ILMORA/Release/release.json"
  }

  fun buildRepoShaSumsUrl(owner: String, repo: String): String {
    val cleanOwner = owner.trim().ifBlank { DEFAULT_GITHUB_OWNER }
    val cleanRepo = repo.trim().ifBlank { DEFAULT_GITHUB_REPO }
    return "https://raw.githubusercontent.com/$cleanOwner/$cleanRepo/$DEFAULT_GITHUB_BRANCH/ILMORA/Release/SHA256SUMS.txt"
  }

  fun saveCachedManifestJson(
    context: Context,
    rawManifestJson: String,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    val clean = rawManifestJson.trim()
    if (clean.isEmpty()) return
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putString(KEY_CACHED_MANIFEST_JSON, clean)
      putLong(KEY_CACHED_MANIFEST_AT_MS, nowMs)
      apply()
    }
  }

  fun loadCachedManifestJson(context: Context): String {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_CACHED_MANIFEST_JSON, "")
      .orEmpty()
  }

  fun getCachedManifestTimestampMs(context: Context): Long {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getLong(KEY_CACHED_MANIFEST_AT_MS, 0L)
  }

  fun toJsonString(context: Context): String {
    val cfg = loadConfig(context)
    val signingSha = UpdateManager.getInstalledSigningSha256List(context).firstOrNull().orEmpty()
    return JSONObject()
      .apply {
        put("updateManifestUrl", cfg.updateManifestUrl)
        put("updateManifestUrlOverride", cfg.updateManifestUrlOverride)
        put("defaultUpdateManifestUrl", DEFAULT_MANIFEST_URL)
        put("manifestConfigured", normalizeManifestUrl(cfg.updateManifestUrl).isNotEmpty())
        put("githubOwner", cfg.githubOwner)
        put("githubRepo", cfg.githubRepo)
        put("repoVisibility", "private")
        put("githubAssetPattern", cfg.githubAssetPattern)
        put("backendBaseUrl", cfg.backendBaseUrl)
        put("backendBaseUrlOverride", cfg.backendBaseUrlOverride)
        put("defaultBackendBaseUrl", DEFAULT_BACKEND_URL)
        put("backendConfigured", normalizeBackendApiBaseUrl(cfg.backendBaseUrl).isNotEmpty())
        put("remindLaterHours", cfg.remindLaterHours)
        put("shareVersionTelemetry", cfg.shareVersionTelemetry)
        put("autoUpdateEnabled", cfg.autoUpdateEnabled)
        put("lastUpdateCheckMs", getLastUpdateCheckMs(context))
        put("lastNotifiedVersionCode", getLastNotifiedVersionCode(context))
        put("updateSourceConfigured", isUpdateSourceConfigured(cfg))
        put("otpWebhookUrl", cfg.otpWebhookUrl)
        put("mapsApiKeyConfigured", cfg.mapsApiKey.isNotBlank())
        put("syncEndpointUrl", cfg.syncEndpointUrl)
        put("versionCode", BuildConfig.VERSION_CODE)
        put("versionName", BuildConfig.VERSION_NAME)
        put("applicationId", BuildConfig.APPLICATION_ID)
        put("signingSha256", signingSha)
        put("approvedSigningSha256", APPROVED_RELEASE_SIGNING_SHA256)
      }
      .toString()
  }

  fun updateFromJson(context: Context, jsonStr: String) {
    val obj = JSONObject(jsonStr)
    val current = loadConfig(context)
    val hasManifestKey = obj.has("updateManifestUrlOverride") || obj.has("updateManifestUrl")
    val nextManifestOverride =
      if (hasManifestKey) {
        val raw =
          if (obj.has("updateManifestUrlOverride")) obj.optString("updateManifestUrlOverride")
          else obj.optString("updateManifestUrl")
        val validated = validateManifestUrl(raw)
        if (validated == DEFAULT_MANIFEST_URL) "" else validated
      } else {
        current.updateManifestUrlOverride
      }
    val hasBackendKey = obj.has("backendBaseUrlOverride") || obj.has("backendBaseUrl")
    val nextBackendOverride =
      if (hasBackendKey) {
        val raw =
          if (obj.has("backendBaseUrlOverride")) obj.optString("backendBaseUrlOverride")
          else obj.optString("backendBaseUrl")
        val validated = validateBackendApiBaseUrl(raw)
        if (validated == DEFAULT_BACKEND_URL) "" else validated
      } else {
        current.backendBaseUrlOverride
      }
    saveConfig(
      context,
      IlmoraNativeConfig(
        updateManifestUrl = nextManifestOverride.ifBlank { DEFAULT_MANIFEST_URL },
        githubOwner =
          if (obj.has("githubOwner")) obj.optString("githubOwner").ifBlank { DEFAULT_GITHUB_OWNER }
          else current.githubOwner,
        githubRepo =
          if (obj.has("githubRepo")) obj.optString("githubRepo").ifBlank { DEFAULT_GITHUB_REPO }
          else current.githubRepo,
        githubAssetPattern =
          if (obj.has("githubAssetPattern")) {
            obj.optString("githubAssetPattern").ifBlank { DEFAULT_GITHUB_ASSET_PATTERN }
          } else current.githubAssetPattern,
        autoUpdateEnabled =
          if (obj.has("autoUpdateEnabled")) obj.optBoolean("autoUpdateEnabled", current.autoUpdateEnabled)
          else current.autoUpdateEnabled,
        otpWebhookUrl =
          if (obj.has("otpWebhookUrl")) obj.optString("otpWebhookUrl") else current.otpWebhookUrl,
        mapsApiKey =
          if (obj.has("mapsApiKey") && obj.optString("mapsApiKey").isNotBlank()) {
            obj.optString("mapsApiKey")
          } else {
            current.mapsApiKey
          },
        syncEndpointUrl =
          if (obj.has("syncEndpointUrl")) obj.optString("syncEndpointUrl") else current.syncEndpointUrl,
        backendBaseUrl = nextBackendOverride.ifBlank { DEFAULT_BACKEND_URL },
        remindLaterHours =
          if (obj.has("remindLaterHours")) {
            obj.optInt("remindLaterHours", current.remindLaterHours).coerceIn(1, 720)
          } else current.remindLaterHours,
        shareVersionTelemetry =
          if (obj.has("shareVersionTelemetry")) {
            obj.optBoolean("shareVersionTelemetry", current.shareVersionTelemetry)
          } else current.shareVersionTelemetry,
        backendBaseUrlOverride = nextBackendOverride,
        updateManifestUrlOverride = nextManifestOverride,
      ),
    )
  }

  fun saveRiderLivePing(context: Context, ping: RiderLivePing) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putBoolean(KEY_RIDER_ON_DUTY, ping.onDuty)
      putString(KEY_RIDER_USER, ping.riderUsername)
      putString(KEY_RIDER_NAME, ping.riderName)
      putString(KEY_RIDER_LAT, ping.lat.toString())
      putString(KEY_RIDER_LNG, ping.lng.toString())
      putFloat(KEY_RIDER_ACC, ping.accuracyMeters)
      putString(KEY_RIDER_AT, ping.updatedAtIso)
      apply()
    }
  }

  fun setRiderOffDuty(context: Context, riderUsername: String) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
      putBoolean(KEY_RIDER_ON_DUTY, false)
      putString(KEY_RIDER_USER, riderUsername)
      apply()
    }
  }

  fun isRiderOnDuty(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_RIDER_ON_DUTY, false)
  }

  fun getActiveRiderUsername(context: Context): String {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_RIDER_USER, "") ?: ""
  }
}

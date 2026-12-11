package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app name and version match AASANI v1_9_0 requirements`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("AASANI", context.getString(R.string.app_name))
    assertEquals("1.9.0", BuildConfig.VERSION_NAME)
    assertEquals(10, BuildConfig.VERSION_CODE)
  }

  @Test
  fun `bundled upgraded HTML asset exists and enforces v1_9_0 AASANI UI, zero-auth customer UX, and BI features`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("index.html").bufferedReader().use { it.readText() }
    val required =
      listOf(
        "ilmora_home_delivery_production_v1",
        "ilmora_customer_session_v1",
        "ilmora_customer_cart_v1",
        "checkLocalAdminStatus",
        "confirmInitialAdminSetup",
        "authenticateLocalAdmin",
        "changeLocalAdminPassword",
        "logoutLocalAdminSession",
        "generateStrongAdminPassword",
        "copySensitiveText",
        "adminInitialSetupBox",
        "initialGeneratedPassInput",
        "toggleInitialGenPassEyeBtn",
        "copyInitialGenPassBtn",
        "confirmInitialPassSavedChk",
        "admGenerateStrongPassBtn",
        "admConfirmNewPassInp",
        "toggleAdminChangePassBtn",
        "Admin Settings → Security → Change Admin Password",
        "Device-Local Limitation",
        "staffUserFixedBadge",
        "evaluateAdminPasswordStrength",
        "rider_makli1",
        "IlmoraAndroidBridge",
        "exportBackupJson",
        "renderCartPage",
        "renderOrdersPage",
        "renderAccountPage",
        "ILM-10001",
        "generateNextCustomerId",
        "hashPasswordStrong",
        "verifyCustomerPassword",
        "optimizeDeliveryRoute",
        "renderOrderTimelineHtml",
        "renderFavoritesPage",
        "renderPublicReviewsPage",
        "renderProductDetailDrawerHtml",
        "attachProductDrawerSwipe",
        "productDrawerSheet",
        "renderSalesProfitSvgChart",
        "__ilmoraOnLocationResult",
        "__ilmoraOnPhotoResult",
        "__ilmoraOnRiderLocationUpdate",
        "__ilmoraOnUpdateCheckResult",
        // v1.8.0 AASANI brand, PWA assets, Soft Blue/Peach Orange theme, device optimization & Admin BI
        "aasani-symbol.png",
        "manifest.webmanifest",
        "sw.js",
        "Developed by ILMORA Technology",
        "data-theme",
        "ilmora_theme_v1",
        "ilmora_perf_tier_v1",
        "getDeviceOptimizationProfile",
        "ensureActiveCustomerProfile",
        "switchLocalCustomerProfile",
        "addLocalProfileForm",
        "data-prod-drawer",
        "data-search-pick",
        "data-cat-page",
        "computeSmartBusinessInsights",
        "renderAdminDrilldownModal",
        "data-pin-report",
        "adminHomeBannerForm",
        "adminUiPrefsForm",
        "applyUiTypographyPrefs",
        "data-adm-list-page",
        "custThemeToggleBtn",
        "toggleThemeMode",
        // v1.4.0 redesigned 3-item Customer Menu & upgraded modules
        "moreMenuBtn",
        "moreMenuDropdown",
        "renderAssistantPage",
        "assistantAiForm",
        "askSmartShopAssistant",
        "__ilmoraOnAssistantResult",
        "renderShoppingListPage",
        "editListItemForm",
        "syncCustomerShoppingLists",
        "__ilmoraOnShoppingListsSynced",
        "triggerShoppingListSync",
        "renderAppUpdatePage",
        "appUpdateCheckBtn",
        "startAppUpdateDownload",
        "cancelAppUpdateDownload",
        "getAppUpdateState",
        "Smart Shop Assistant",
        "Family Shopping List",
        "App Update",
        "adminSupportContactForm",
        "cfgGithubOwnerInp",
        "cfgGithubRepoInp",
        "cfgGithubAssetInp",
        "triggerNativeUpdateCheck",
        // Part 1: Ultimate Admin Command Center
        "adminDesktopSidebar",
        "adminGlobalSearchInp",
        "adminNotifBellBtn",
        "requireAdminAuth",
        "recordAdminAuditLog",
        "computeAdminNotifications",
        "runAdminGlobalSearch",
        "renderAdminOverviewModule",
        "renderAdminOrdersOpsModule",
        "renderAdminWarehousesModule",
        "renderAdminSettingsAuditModule",
        "adminAuditLogs",
        // Part 4 & Part 5: GitHub Control Center, Release Management & In-App Update System
        "howiearn53-cyber",
        "ILMORA-Technology-s",
        "renderUpdatePromptModalHtml",
        "updatePermStep1",
        "updateMandatoryExplain",
        "GitHub Control Center",
        "App Update Management",
        "renderInAppUpdateBanner",
        "inAppUpdateNowBtn",
        "inAppUpdateLaterBtn",
        "selectApkFromDevice",
        "__ilmoraOnApkSelected",
        "__ilmoraOnGitHubSnapshot",
        "__ilmoraOnGitHubContents",
        "__ilmoraOnReleasePublishResult",
        // Part 3: Complete Financial Ledger, COD, Rider Settlement & Accounting
        "CHART_OF_ACCOUNTS",
        "EXPENSE_CATEGORIES",
        "journalTransactions",
        "postJournalTransactionOnStore",
        "reverseJournalTransaction",
        "computeDailyClosing",
        "FINANCIAL_REPORT_CATALOG",
        "generateFinancialReportModel",
        "buildCustomerLedgers",
        "buildRiderLedgers",
        "buildSupplierLedgers",
        "openingBalanceForm",
        "riderConfirmDeliverForm",
        "riderCashHandoverForm",
        "riderDigitalSettlementForm",
        "Rider fuel and delivery",
        "My Personal COD &amp; Account Ledger",
        "exportFinancialReportCsv",
        // Production Update Automation & Admin Rollback
        "data-open-update-installer",
        "data-gh-rollback-tag",
        "ilmora-production",
        "Pin Metadata",
      )
    required.forEach { symbol ->
      assertTrue("Missing upgraded HTML symbol: $symbol", html.contains(symbol))
    }

    // Cleanup verification: single Customer bottom nav (5 items), no duplicate top header nav buttons, no blocking Google Fonts, no legacy placeholder expense label, and legacy Customer Menu options fully removed
    listOf("mShopBtn", "mFavBtn", "mOrdersBtn", "mCartBtn", "mAccountBtn", "checkoutSubmitting", "refKey")
      .forEach { symbol ->
        assertTrue("Missing cleaned customer/mutation symbol: $symbol", html.contains(symbol))
      }
    listOf(
        "openFavBtn",
        "openAccountBtn",
        "openOrdersBtn",
        "openCartBtn",
        "fonts.googleapis.com",
        "Product Purchasing",
        "renderHelpCenterPage",
        "renderSettingsPage",
        "renderPrivacyPoliciesPage",
        "renderAboutPage",
        "menuHelp",
        "menuSettings",
        "menuPrivacy",
        "menuAbout",
        "check_updates",
        "settingsLangToggleBtn",
        "toggleAutoUpdateBtn",
        "Faheem7213",
        "ADMIN_PASSWORD",
        "\"ILMORA-Technology\"",
        "/ILMORA-Technology/",
        "ilmora-technologies",
        "staffBackendUrlInp",
        "staffBackendBox",
        "ilmora_admin",
        "recoverAdminPassword",
        "adminRecoverForm",
        "openAdminRecoverBtn",
        "resolveConfiguredAdminBackendUrl",
        "setupInitialAdminAccount",
        "customerLoginForm",
        "customerRegisterForm",
        "forgotRequestForm",
        "forgotResetForm",
        "__ilmoraOnOtpResult",
        "customerLogoutBtn",
        "cfgOtpUrlInp",
        "data-open-auth",
        "returnViewAfterAuth",
        "accountAuthTab",
        "renderProductDetailPage",
        "data-quick-view",
        "selectedProductId",
      )
      .forEach { removed ->
        assertFalse("Removed duplicate/legacy artifact or secret should not exist: $removed", html.contains(removed))
      }
  }

  @Test
  fun `manifest declares Play-compliant least-privilege permissions only`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val pkgInfo =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
      }
    val perms = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
    val required =
      setOf(
        android.Manifest.permission.INTERNET,
        android.Manifest.permission.ACCESS_NETWORK_STATE,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
        android.Manifest.permission.FOREGROUND_SERVICE,
        android.Manifest.permission.FOREGROUND_SERVICE_LOCATION,
        android.Manifest.permission.POST_NOTIFICATIONS,
        android.Manifest.permission.REQUEST_INSTALL_PACKAGES,
      )
    required.forEach { perm ->
      assertTrue("Missing required permission: $perm", perms.contains(perm))
    }

    assertFalse("Must not request CAMERA permission", perms.contains(android.Manifest.permission.CAMERA))
    assertFalse(
      "Must not request broad READ_EXTERNAL_STORAGE",
      perms.contains(android.Manifest.permission.READ_EXTERNAL_STORAGE),
    )
    assertFalse(
      "Must not request READ_MEDIA_IMAGES",
      perms.contains(android.Manifest.permission.READ_MEDIA_IMAGES),
    )

    val allowed =
      required +
        setOf(
          "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
          "com.google.android.providers.gsf.permission.READ_GSERVICES",
          android.Manifest.permission.WAKE_LOCK,
          android.Manifest.permission.RECEIVE_BOOT_COMPLETED,
        )
    assertTrue("Unexpected permissions: ${perms - allowed}", (perms - allowed).isEmpty())
  }

  @Test
  fun `config store persists GitHub settings, auto update throttling, dismissed versions, and rider duty`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    IlmoraConfigStore.saveConfig(
      context,
      IlmoraNativeConfig(
        updateManifestUrl = "https://updates.ilmora.pk/manifest.json",
        githubOwner = "ilmoratech",
        githubRepo = "ilmora-android",
        githubAssetPattern = "ilmora-release.apk",
        autoUpdateEnabled = true,
        otpWebhookUrl = "https://api.ilmora.pk/otp",
        mapsApiKey = "",
        syncEndpointUrl = "https://api.ilmora.pk/sync",
      ),
    )
    val loaded = IlmoraConfigStore.loadConfig(context)
    assertEquals("https://updates.ilmora.pk/manifest.json", loaded.updateManifestUrl)
    assertEquals("ilmoratech", loaded.githubOwner)
    assertEquals("ilmora-android", loaded.githubRepo)
    assertEquals("ilmora-release.apk", loaded.githubAssetPattern)
    assertTrue(loaded.autoUpdateEnabled)
    assertTrue(IlmoraConfigStore.isUpdateSourceConfigured(loaded))
    assertEquals("https://api.ilmora.pk/otp", loaded.otpWebhookUrl)
    assertEquals("https://api.ilmora.pk/sync", loaded.syncEndpointUrl)

    // 12-hour throttling check
    val t0 = 1_700_000_000_000L
    assertTrue(IlmoraConfigStore.shouldRunAutoUpdateCheck(context, nowMs = t0))
    IlmoraConfigStore.recordUpdateCheckTimestamp(context, nowMs = t0)
    assertFalse(IlmoraConfigStore.shouldRunAutoUpdateCheck(context, nowMs = t0 + 60_000L))
    assertTrue(
      IlmoraConfigStore.shouldRunAutoUpdateCheck(context, nowMs = t0 + 13L * 60L * 60L * 1000L)
    )

    IlmoraConfigStore.setAutoUpdateEnabled(context, false)
    assertFalse(
      IlmoraConfigStore.shouldRunAutoUpdateCheck(context, nowMs = t0 + 24L * 60L * 60L * 1000L)
    )

    IlmoraConfigStore.markOptionalVersionDismissed(context, 5)
    assertEquals(5, IlmoraConfigStore.getDismissedOptionalVersionCode(context))

    val ping =
      RiderLivePing(
        riderUsername = "rider_makli1",
        riderName = "Makli Rider",
        lat = 24.7541,
        lng = 67.9012,
        accuracyMeters = 12f,
        updatedAtIso = "2026-12-04T10:00:00Z",
        onDuty = true,
      )
    IlmoraConfigStore.saveRiderLivePing(context, ping)
    assertTrue(IlmoraConfigStore.isRiderOnDuty(context))
    assertEquals("rider_makli1", IlmoraConfigStore.getActiveRiderUsername(context))
    IlmoraConfigStore.setRiderOffDuty(context, "rider_makli1")
    assertFalse(IlmoraConfigStore.isRiderOnDuty(context))
  }

  @Test
  fun `otp gateway rejects unconfigured endpoints without generating fake OTP`() = runBlocking {
    val raw = OtpGatewayClient.requestRecoveryOtp("", "+923001234567")
    val json = JSONObject(raw)
    assertFalse(json.getBoolean("ok"))
    assertFalse(json.getBoolean("configured"))
  }

  @Test
  fun `update manager enforces HTTPS manifest URL and parses versionCode comparison accurately`() =
    runBlocking {
      val result = UpdateManager.fetchManifest("http://insecure.ilmora.pk/manifest.json")
      assertTrue(result.isFailure)

      val optionalNewer =
        UpdateManager.parseManifestJson(
          body =
            """
            {
              "versionName": "1.3.0",
              "versionCode": 4,
              "apkDownloadUrl": "https://github.com/ilmoratech/ilmora/releases/download/v1.3.0/ilmora.apk",
              "releaseNotes": "Faster cart checkout and barcode search",
              "importance": "optional",
              "mandatoryUpdate": false,
              "minimumSupportedVersion": 2,
              "releaseDate": "2026-12-10"
            }
            """.trimIndent(),
          currentVersionCode = 3,
          currentVersionName = "1.2.0",
        )
      assertTrue(optionalNewer.updateAvailable)
      assertFalse(optionalNewer.mandatory)
      assertEquals(UpdateImportance.OPTIONAL, optionalNewer.importance)
      assertEquals(4, optionalNewer.versionCode)

      val forcedByMinSupported =
        UpdateManager.parseManifestJson(
          body =
            """
            {
              "versionName": "1.4.0",
              "versionCode": 5,
              "apkDownloadUrl": "https://github.com/ilmoratech/ilmora/releases/download/v1.4.0/ilmora.apk",
              "releaseNotes": "Critical security update",
              "importance": "optional",
              "mandatoryUpdate": false,
              "minimumSupportedVersion": 4
            }
            """.trimIndent(),
          currentVersionCode = 3,
          currentVersionName = "1.2.0",
        )
      assertTrue(forcedByMinSupported.updateAvailable)
      assertTrue(forcedByMinSupported.mandatory)
      assertEquals(UpdateImportance.MANDATORY, forcedByMinSupported.importance)
    }

  @Test
  fun `update manager parses GitHub release JSON with APK asset and companion metadata`() {
    val releaseJson =
      """
      {
        "tag_name": "v1.3.0",
        "name": "ILMORA v1.3.0",
        "published_at": "2026-12-12T08:00:00Z",
        "body": "versionCode: 4\nimportance: important\nImproved Makli zone speed",
        "assets": [
          {
            "name": "ilmora-release.apk",
            "browser_download_url": "https://github.com/ilmoratech/ilmora/releases/download/v1.3.0/ilmora-release.apk"
          },
          {
            "name": "version.json",
            "browser_download_url": "https://github.com/ilmoratech/ilmora/releases/download/v1.3.0/version.json"
          }
        ]
      }
      """.trimIndent()

    val parsedFromBody =
      UpdateManager.parseGitHubReleaseJson(
        releaseRaw = releaseJson,
        companionManifestRaw = null,
        assetPattern = "ilmora-release.apk",
        currentVersionCode = 3,
        currentVersionName = "1.2.0",
      )
    assertTrue(parsedFromBody.updateAvailable)
    assertEquals("1.3.0", parsedFromBody.versionName)
    assertEquals(4, parsedFromBody.versionCode)
    assertEquals(UpdateImportance.IMPORTANT, parsedFromBody.importance)
    assertFalse(parsedFromBody.mandatory)
    assertEquals(
      "https://github.com/ilmoratech/ilmora/releases/download/v1.3.0/ilmora-release.apk",
      parsedFromBody.apkDownloadUrl,
    )

    val sameVersion =
      UpdateManager.parseGitHubReleaseJson(
        releaseRaw = releaseJson,
        companionManifestRaw = null,
        assetPattern = ".apk",
        currentVersionCode = 4,
        currentVersionName = "1.3.0",
      )
    assertFalse(sameVersion.updateAvailable)
  }

  @Test
  fun `apk verifier rejects missing or invalid archive files before install`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bogus = File(context.cacheDir, "invalid_test.apk").apply { writeText("not-an-apk") }
    val check =
      runCatching {
        UpdateManager.verifyDownloadedApkCompatibility(
          context = context,
          apkFile = bogus,
          expectedMinVersionCode = 4,
        )
      }
    assertTrue(check.isFailure)
    bogus.delete()
  }

  @Test
  fun `location helper rejects zero-zero and stale coordinates`() {
    val invalidZero =
      Location("gps").apply {
        latitude = 0.0
        longitude = 0.0
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
      }
    assertFalse(LocationHelper.isFreshLocation(invalidZero))

    val stale =
      Location("gps").apply {
        latitude = 24.754
        longitude = 67.901
        time = System.currentTimeMillis() - 120_000L
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - 120_000_000_000L
      }
    assertFalse(LocationHelper.isFreshLocation(stale))

    val validFresh =
      Location("gps").apply {
        latitude = 24.754
        longitude = 67.901
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
      }
    assertTrue(LocationHelper.isFreshLocation(validFresh))
  }

  @Test
  fun `config store defaults to official ILMORA-Technology-s repo, purges private raw GitHub URLs, caches manifest, and enforces remind later cooldown`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("ilmora_native_config_v1", Context.MODE_PRIVATE).edit().clear().commit()
    val initial = IlmoraConfigStore.loadConfig(context)
    assertEquals("howiearn53-cyber", initial.githubOwner)
    assertEquals("ILMORA-Technology-s", initial.githubRepo)
    assertEquals(IlmoraConfigStore.DEFAULT_MANIFEST_URL, initial.updateManifestUrl)
    assertEquals(
      "53:CB:52:3F:B1:66:E4:3B:4F:21:CA:CB:1F:26:09:A0:11:7F:3A:EA:33:07:6D:78:D8:4D:47:8F:F8:55:FF:83",
      IlmoraConfigStore.APPROVED_RELEASE_SIGNING_SHA256,
    )

    // Verify automatic repo migration and purge of stale private GitHub raw URLs
    IlmoraConfigStore.saveConfig(
      context,
      IlmoraNativeConfig(
        githubOwner = "howiearn53-cyber",
        githubRepo = "ILMORA-Technology",
        updateManifestUrl = "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/latest/download/version.json",
      ),
    )
    val migratedOld = IlmoraConfigStore.loadConfig(context)
    assertEquals("ILMORA-Technology-s", migratedOld.githubRepo)
    assertEquals(IlmoraConfigStore.DEFAULT_MANIFEST_URL, migratedOld.updateManifestUrl)

    IlmoraConfigStore.saveConfig(
      context,
      IlmoraNativeConfig(
        githubOwner = "howiearn53-cyber",
        githubRepo = "ilmora-technologies",
        updateManifestUrl = "https://raw.githubusercontent.com/howiearn53-cyber/ilmora-technologies/main/APK/version.json",
      ),
    )
    val migratedPrev = IlmoraConfigStore.loadConfig(context)
    assertEquals("ILMORA-Technology-s", migratedPrev.githubRepo)
    assertEquals(IlmoraConfigStore.DEFAULT_MANIFEST_URL, migratedPrev.updateManifestUrl)

    // Public Cloudflare R2 manifest URL override persists cleanly and activates update source
    IlmoraConfigStore.updateFromJson(
      context,
      JSONObject().put("updateManifestUrlOverride", "https://updates.ilmora.pk/aasani/manifest.json").toString(),
    )
    val r2Cfg = IlmoraConfigStore.loadConfig(context)
    assertEquals("https://updates.ilmora.pk/aasani/manifest.json", r2Cfg.updateManifestUrl)
    assertEquals("https://updates.ilmora.pk/aasani/manifest.json", r2Cfg.updateManifestUrlOverride)
    assertTrue(IlmoraConfigStore.isUpdateSourceConfigured(r2Cfg))

    // Verify manifest offline cache persistence
    val sampleCache = """{"version":"1.9.0","version_code":10}"""
    IlmoraConfigStore.saveCachedManifestJson(context, sampleCache, nowMs = 1_750_000_000_000L)
    assertEquals(sampleCache, IlmoraConfigStore.loadCachedManifestJson(context))
    assertEquals(1_750_000_000_000L, IlmoraConfigStore.getCachedManifestTimestampMs(context))

    val t0 = 1_750_000_000_000L
    IlmoraConfigStore.markOptionalVersionDismissed(context, 7, nowMs = t0)
    assertTrue(IlmoraConfigStore.isReminderSuppressed(context, 7, nowMs = t0 + 3600_000L))
    assertFalse(IlmoraConfigStore.isReminderSuppressed(context, 7, nowMs = t0 + 25L * 3600_000L))
    assertFalse(IlmoraConfigStore.isReminderSuppressed(context, 8, nowMs = t0 + 3600_000L))
  }

  @Test
  fun `update manager verifies sha256 digest and rejects tag pages or mismatched checksums`() {
    assertFalse(
      UpdateManager.isDirectApkAssetUrl("https://github.com/howiearn53-cyber/ILMORA-Technology/releases/tag/v1.3.0")
    )
    assertTrue(
      UpdateManager.isDirectApkAssetUrl("https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.3.0/ILMORA_v1.3.0.apk")
    )

    val expectedSha = "a".repeat(64)
    val relJson =
      """
      {
        "tag_name": "v1.3.0",
        "name": "ILMORA v1.3.0 Production",
        "published_at": "2026-12-15T10:00:00Z",
        "body": "versionCode: 4\nimportance: optional\nApkSha256: $expectedSha",
        "assets": [
          {
            "name": "ILMORA_v1.3.0.apk",
            "size": 12345678,
            "digest": "sha256:$expectedSha",
            "browser_download_url": "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.3.0/ILMORA_v1.3.0.apk"
          }
        ]
      }
      """.trimIndent()
    val parsed = UpdateManager.parseGitHubReleaseJson(relJson, currentVersionCode = 3, currentVersionName = "1.2.0")
    assertTrue(parsed.updateAvailable)
    assertEquals("ILMORA v1.3.0 Production", parsed.releaseTitle)
    assertEquals(expectedSha, parsed.apkSha256)
    assertEquals(12345678L, parsed.apkSizeBytes)

    val context = ApplicationProvider.getApplicationContext<Context>()
    val dummyApk = File(context.cacheDir, "mismatch_sha.apk").apply {
      outputStream().use { out ->
        out.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        out.write(ByteArray(120_000) { 1 })
      }
    }
    val mismatch =
      runCatching {
        UpdateManager.verifyDownloadedApkCompatibility(
          context = context,
          apkFile = dummyApk,
          expectedMinVersionCode = 4,
          expectedApkSha256 = expectedSha,
        )
      }
    assertTrue(mismatch.isFailure)
    assertTrue(mismatch.exceptionOrNull()?.message?.contains("SHA-256") == true)
    dummyApk.delete()
  }

  @Test
  fun `github control client blocks protected critical repository paths`() {
    assertTrue(GitHubControlClient.isProtectedRepoPath(".git/config"))
    assertTrue(GitHubControlClient.isProtectedRepoPath("app/debug.keystore"))
    assertTrue(GitHubControlClient.isProtectedRepoPath(".env"))
    assertTrue(GitHubControlClient.isProtectedRepoPath("local.properties"))
    assertTrue(GitHubControlClient.isProtectedRepoPath("app/google-services.json"))
    assertTrue(GitHubControlClient.isProtectedRepoPath("../outside.txt"))
    assertFalse(GitHubControlClient.isProtectedRepoPath("docs/release-notes.md"))
    assertFalse(GitHubControlClient.isProtectedRepoPath("README.md"))
  }

  @Test
  fun `update manager rejects draft prerelease missing apk and package mismatch`() {
    val draftJson =
      """
      {
        "tag_name": "v1.3.0-draft",
        "draft": true,
        "prerelease": false,
        "assets": [
          { "name": "ILMORA_v1.3.0.apk", "browser_download_url": "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.3.0/ILMORA_v1.3.0.apk" }
        ]
      }
      """.trimIndent()
    val draftParsed = UpdateManager.parseGitHubReleaseJson(draftJson, currentVersionCode = 3, currentVersionName = "1.2.0")
    assertFalse(draftParsed.updateAvailable)
    assertTrue(draftParsed.validationError.contains("draft", ignoreCase = true))

    val prereleaseJson =
      """
      {
        "tag_name": "v1.3.0-rc1",
        "draft": false,
        "prerelease": true,
        "assets": [
          { "name": "ILMORA_v1.3.0.apk", "browser_download_url": "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.3.0/ILMORA_v1.3.0.apk" }
        ]
      }
      """.trimIndent()
    val preParsed = UpdateManager.parseGitHubReleaseJson(prereleaseJson, currentVersionCode = 3, currentVersionName = "1.2.0")
    assertFalse(preParsed.updateAvailable)
    assertTrue(preParsed.validationError.contains("pre-release", ignoreCase = true))

    val noApkJson =
      """
      {
        "tag_name": "v1.3.0",
        "draft": false,
        "prerelease": false,
        "body": "versionCode: 4",
        "assets": []
      }
      """.trimIndent()
    val noApkParsed = UpdateManager.parseGitHubReleaseJson(noApkJson, currentVersionCode = 3, currentVersionName = "1.2.0")
    assertFalse(noApkParsed.updateAvailable)
    assertFalse(noApkParsed.hasApkAsset)
    assertTrue(noApkParsed.validationError.contains(".apk", ignoreCase = true))

    val wrongPkgManifest =
      UpdateManager.parseManifestJson(
        body =
          """
          {
            "versionName": "1.3.0",
            "versionCode": 4,
            "packageId": "com.wrong.package",
            "apkDownloadUrl": "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.3.0/app.apk"
          }
          """.trimIndent(),
        currentVersionCode = 3,
        currentVersionName = "1.2.0",
      )
    assertFalse(wrongPkgManifest.updateAvailable)
    assertTrue(wrongPkgManifest.validationError.contains("Package ID", ignoreCase = true))
  }

  @Test
  fun `update manager formats 404 repo errors clearly and cleans stale cache files`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val updatesDir = File(context.cacheDir, "ilmora_test_updates").apply { mkdirs() }
    val stalePart = File(updatesDir, "ilmora_update_v2.apk.part").apply { writeText("stale") }
    val activeFiles = UpdateManager.getUpdateCacheFiles(updatesDir, 4)
    assertEquals("ilmora_update_v4.apk", activeFiles.apkFile.name)
    assertEquals("ilmora_update_v4.apk.part", activeFiles.partFile.name)
    assertEquals("ilmora_update_v4.etag", activeFiles.etagFile.name)

    UpdateManager.cleanupStaleUpdateFiles(updatesDir, keepVersionCode = 4)
    assertFalse(stalePart.exists())
    updatesDir.deleteRecursively()
  }

  @Test
  fun `update manager parses canonical schema fields and rollback pin`() {
    val canonicalJson =
      """
      {
        "applicationName": "ILMORA",
        "packageName": "com.aistudio.ilmora.kxmpzq",
        "versionName": "1.3.1",
        "versionCode": 5,
        "apkUrl": "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.3.1/ILMORA_v1.3.1.apk",
        "sha256": "${"b".repeat(64)}",
        "apkSizeBytes": 9876543,
        "mandatory": true,
        "minimumSupportedVersion": 4,
        "rollback": true,
        "releaseNotes": "Pinned rollback release",
        "releaseDate": "2026-12-20"
      }
      """.trimIndent()

    val parsed =
      UpdateManager.parseManifestJson(
        body = canonicalJson,
        currentVersionCode = 4,
        currentVersionName = "1.3.0",
      )
    assertTrue(parsed.updateAvailable)
    assertTrue(parsed.mandatory)
    assertTrue(parsed.rollback)
    assertEquals("com.aistudio.ilmora.kxmpzq", parsed.packageId)
    assertEquals("b".repeat(64), parsed.apkSha256)
    assertEquals(
      "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.3.1/ILMORA_v1.3.1.apk",
      parsed.apkDownloadUrl,
    )
  }

  @Test
  fun `apk verifier fails closed when requireSha256 is enabled without checksum`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dummyApk = File(context.cacheDir, "missing_sha_fail_closed.apk").apply {
      outputStream().use { out ->
        out.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        out.write(ByteArray(120_000) { 2 })
      }
    }
    val err =
      runCatching {
        UpdateManager.verifyDownloadedApkCompatibility(
          context = context,
          apkFile = dummyApk,
          expectedMinVersionCode = 5,
          expectedApkSha256 = "",
          requireSha256 = true,
        )
      }
    assertTrue(err.isFailure)
    assertTrue(err.exceptionOrNull()?.message?.contains("SHA-256", ignoreCase = true) == true)
    assertFalse("Corrupted/unverified APK should be deleted fail-closed", dummyApk.exists())
  }

  @Test
  fun `config store suppresses duplicate notifications for same versionCode`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertTrue(IlmoraConfigStore.shouldNotifyVersion(context, 6))
    IlmoraConfigStore.markVersionNotified(context, 6)
    assertFalse(IlmoraConfigStore.shouldNotifyVersion(context, 6))
    assertTrue(IlmoraConfigStore.shouldNotifyVersion(context, 7))
  }

  @Test
  fun `work manager schedules and cancels periodic update checks cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule.waitForIdle()
    WorkManagerTestInitHelper.initializeTestWorkManager(context)

    IlmoraConfigStore.setAutoUpdateEnabled(context, true)
    UpdateScheduler.schedulePeriodicCheck(context)
    val wm = WorkManager.getInstance(context)
    val scheduled = wm.getWorkInfosForUniqueWork(UpdateScheduler.PERIODIC_WORK_NAME).get()
    assertTrue("Expected periodic WorkManager job to be enqueued", scheduled.isNotEmpty())
    assertTrue(
      scheduled.any {
        it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
      }
    )

    IlmoraConfigStore.setAutoUpdateEnabled(context, false)
    UpdateScheduler.schedulePeriodicCheck(context)
    val cancelled = wm.getWorkInfosForUniqueWork(UpdateScheduler.PERIODIC_WORK_NAME).get()
    assertTrue(cancelled.isEmpty() || cancelled.all { it.state == WorkInfo.State.CANCELLED })
  }

  @Test
  fun `smart shop assistant and shopping list sync handle unconfigured or blank inputs safely`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val blankAiRaw =
        SmartShopAssistantEngine.queryCatalogAssistant(
          context = context,
          requestJson = JSONObject().put("query", "   ").toString(),
        )
      val blankAiJson = JSONObject(blankAiRaw)
      assertFalse(blankAiJson.getBoolean("ok"))

      IlmoraConfigStore.saveConfig(
        context,
        IlmoraNativeConfig(backendBaseUrl = "", syncEndpointUrl = ""),
      )
      val unconfiguredSyncRaw =
        CustomerListSyncClient.syncShoppingLists(
          context = context,
          requestJson = JSONObject().put("customerId", "ILM-10001").toString(),
        )
      val unconfiguredSyncJson = JSONObject(unconfiguredSyncRaw)
      assertFalse(unconfiguredSyncJson.getBoolean("ok"))
      assertFalse(unconfiguredSyncJson.getBoolean("configured"))
    }

  @Test
  fun `local admin auth manager generates strong random passwords, requires confirmation, protects without plaintext, persists across launches, and supports password change`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("ilmora_local_admin_auth_v1", Context.MODE_PRIVATE).edit().clear().commit()
    LocalAdminAuthManager.resetVolatileStateForTests()
    val testProtector = LocalAdminAuthManager.createTestKeyProtector()

    assertEquals("admin", LocalAdminAuthManager.FIXED_ADMIN_USERNAME)

    // 1. Cryptographically random strong password composition check
    val sampleA = LocalAdminAuthManager.generateStrongPassword()
    val sampleB = LocalAdminAuthManager.generateStrongPassword()
    assertTrue(sampleA.length >= 16)
    assertTrue(sampleA.any { it in 'A'..'Z' })
    assertTrue(sampleA.any { it in 'a'..'z' })
    assertTrue(sampleA.any { it in '0'..'9' })
    assertTrue(sampleA.any { !it.isLetterOrDigit() })
    assertTrue("Two SecureRandom passwords must differ", sampleA != sampleB)

    // 2. First-run check generates initial random password and holds only in memory until confirmed
    val statusInitial = JSONObject(LocalAdminAuthManager.checkStatusInternal(context, testProtector))
    assertTrue(statusInitial.getBoolean("ok"))
    assertFalse(statusInitial.getBoolean("initialized"))
    assertTrue(statusInitial.getBoolean("setupRequired"))
    assertTrue(statusInitial.getBoolean("deviceLocal"))
    val generatedPw = statusInitial.getString("generatedPassword")
    assertTrue(generatedPw.length >= 16)
    assertEquals(null, LocalAdminAuthManager.validatePasswordComplexity(generatedPw))

    // Unconfirmed setup must be rejected
    val unconfirmed =
      JSONObject(LocalAdminAuthManager.confirmInitialSetupInternal(context, confirmedSaved = false, protector = testProtector))
    assertFalse(unconfirmed.getBoolean("ok"))

    // 3. Confirmed setup persists salted hash encrypted via KeyProtector without plaintext on disk
    val confirmed =
      JSONObject(LocalAdminAuthManager.confirmInitialSetupInternal(context, confirmedSaved = true, protector = testProtector, nowMs = 1_000_000L))
    assertTrue(confirmed.getBoolean("ok"))
    assertTrue(confirmed.getBoolean("initialized"))
    val initialToken = confirmed.getString("token")
    assertTrue(LocalAdminAuthManager.isSessionValid(initialToken, nowMs = 1_001_000L))

    val rawPrefs = context.getSharedPreferences("ilmora_local_admin_auth_v1", Context.MODE_PRIVATE).all
    assertFalse("Plaintext password must never be stored", rawPrefs.values.any { it.toString().contains(generatedPw) })
    assertFalse("Hash/record must not expose admin literal in plaintext", rawPrefs.values.any { it.toString().contains("\"hashB64\"") })

    // 4. Subsequent launch / upgrade check must preserve stored credentials and not regenerate
    val statusAfter = JSONObject(LocalAdminAuthManager.checkStatusInternal(context, testProtector))
    assertTrue(statusAfter.getBoolean("ok"))
    assertTrue(statusAfter.getBoolean("initialized"))
    assertFalse(statusAfter.getBoolean("setupRequired"))
    assertFalse(statusAfter.has("generatedPassword"))

    // 5. Rejects non-admin username and wrong password; accepts fixed 'admin' + generated password
    val wrongUser =
      JSONObject(LocalAdminAuthManager.authenticateInternal(context, "rider_makli1", generatedPw, testProtector, nowMs = 1_002_000L))
    assertFalse(wrongUser.getBoolean("ok"))

    val wrongPass =
      JSONObject(LocalAdminAuthManager.authenticateInternal(context, "admin", "WrongPass#1", testProtector, nowMs = 1_003_000L))
    assertFalse(wrongPass.getBoolean("ok"))

    val goodLogin =
      JSONObject(LocalAdminAuthManager.authenticateInternal(context, "admin", generatedPw, testProtector, nowMs = 1_004_000L))
    assertTrue(goodLogin.getBoolean("ok"))
    val sessionToken = goodLogin.getString("token")

    // 6. Change password requires current password, strong complexity, and confirmation; invalidates old password & sessions
    val badChangeConfirm =
      JSONObject(LocalAdminAuthManager.changePasswordInternal(context, sessionToken, generatedPw, "StrongNew#2026", "Mismatch#2026", testProtector, nowMs = 1_005_000L))
    assertFalse(badChangeConfirm.getBoolean("ok"))

    val badChangeCur =
      JSONObject(LocalAdminAuthManager.changePasswordInternal(context, sessionToken, "NotCurrent#1", "StrongNew#2026", "StrongNew#2026", testProtector, nowMs = 1_005_000L))
    assertFalse(badChangeCur.getBoolean("ok"))

    val newStrongPass = "Ilmora@Admin#2026"
    val goodChange =
      JSONObject(LocalAdminAuthManager.changePasswordInternal(context, sessionToken, generatedPw, newStrongPass, newStrongPass, testProtector, nowMs = 1_006_000L))
    assertTrue(goodChange.getBoolean("ok"))
    val rotatedToken = goodChange.getString("token")
    assertTrue(rotatedToken != sessionToken)
    assertFalse("Old token must be invalidated immediately", LocalAdminAuthManager.isSessionValid(sessionToken, nowMs = 1_006_500L))
    assertTrue("New token must be active", LocalAdminAuthManager.isSessionValid(rotatedToken, nowMs = 1_006_500L))

    val oldPassLogin =
      JSONObject(LocalAdminAuthManager.authenticateInternal(context, "admin", generatedPw, testProtector, nowMs = 1_007_000L))
    assertFalse("Old password must stop working immediately after rotation", oldPassLogin.getBoolean("ok"))

    val newPassLogin =
      JSONObject(LocalAdminAuthManager.authenticateInternal(context, "admin", newStrongPass, testProtector, nowMs = 1_008_000L))
    assertTrue("New password must authenticate cleanly", newPassLogin.getBoolean("ok"))
    val finalToken = newPassLogin.getString("token")

    // 7. Logout invalidates token
    LocalAdminAuthManager.logout(finalToken)
    assertFalse(LocalAdminAuthManager.isSessionValid(finalToken, nowMs = 1_008_500L))

    // 8. Rate-limiting blocks repeated failed guesses cleanly
    for (i in 1..5) {
      val failAttempt =
        JSONObject(LocalAdminAuthManager.authenticateInternal(context, "admin", "BadGuess!$i", testProtector, nowMs = 1_010_000L + i))
      assertFalse(failAttempt.getBoolean("ok"))
    }
    val lockedAttempt =
      JSONObject(LocalAdminAuthManager.authenticateInternal(context, "admin", newStrongPass, testProtector, nowMs = 1_010_100L))
    assertFalse("Cooldown lockout should block even valid attempt temporarily", lockedAttempt.getBoolean("ok"))
    assertTrue(lockedAttempt.getString("message").contains("Too many", ignoreCase = true))

    val afterCooldown =
      JSONObject(LocalAdminAuthManager.authenticateInternal(context, "admin", newStrongPass, testProtector, nowMs = 1_080_000L))
    assertTrue("Valid login succeeds after lockout cooldown expires", afterCooldown.getBoolean("ok"))
  }

  @Test
  fun `device optimization helper builds valid telemetry profile and auto update defaults to enabled`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertTrue("Periodic auto-update should default to enabled (true)", IlmoraNativeConfig().autoUpdateEnabled)
    val profile = DeviceOptimizationHelper.detectProfile(context)
    assertTrue(profile.tier in setOf("performance", "balanced", "high_quality"))
    assertTrue(profile.cpuCores >= 1)
    assertTrue(profile.totalRamMb >= 512L)

    val json = JSONObject(DeviceOptimizationHelper.toJsonString(context))
    assertEquals(profile.tier, json.getString("tier"))
    assertEquals(profile.cpuCores, json.getInt("cpuCores"))
    assertEquals(profile.totalRamMb, json.getLong("totalRamMb"))
    assertEquals(profile.isLowRamDevice, json.getBoolean("isLowRamDevice"))
  }

  @Test
  fun `update manager extracts sha256 from companion checksum files and populates manifest cleanly`() {
    val expectedHex = "c".repeat(64)
    val sumsTxt =
      """
      $expectedHex  AASANI_v1.8.0.apk
      ${"d".repeat(64)}  release.json
      """.trimIndent()
    assertEquals(
      expectedHex,
      UpdateManager.extractSha256FromChecksumText(sumsTxt, preferredFileName = "AASANI_v1.8.0.apk"),
    )

    val relJson =
      """
      {
        "tag_name": "v1.8.0",
        "name": "AASANI v1.8.0 (Build 9)",
        "published_at": "2026-12-09T10:00:00Z",
        "body": "versionName: 1.8.0\nversionCode: 9\nimportance: optional",
        "assets": [
          {
            "name": "AASANI_v1.8.0.apk",
            "size": 22204252,
            "browser_download_url": "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.8.0/AASANI_v1.8.0.apk"
          }
        ]
      }
      """.trimIndent()
    val parsed =
      UpdateManager.parseGitHubReleaseJson(
        releaseRaw = relJson,
        companionManifestRaw = null,
        assetPattern = ".apk",
        currentVersionCode = 8,
        currentVersionName = "1.7.0",
        companionChecksumHex = expectedHex,
      )
    assertTrue(parsed.updateAvailable)
    assertTrue(parsed.hasTrustedChecksum)
    assertEquals(expectedHex, parsed.apkSha256)
    assertEquals(9, parsed.versionCode)
  }

  @Test
  fun `AASANI soft blue and peach orange tokens, shared UI components, and privacy-clean customer update flow are present`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("index.html").bufferedReader().use { it.readText() }

    listOf(
        "--ilmora-bg: #EEF5FC",
        "--ilmora-primary: #1D63D8",
        "--ilmora-accent: #F26B21",
        "function StatusBadge(",
        "function ActionButton(",
        "function SectionHeader(",
        "function ModalSheet(",
        "function ProductCard(",
        "function UpdateStatusSheet(",
        "function renderProductDetailDrawerHtml(",
        "var UpdateController =",
        "Update not available",
        "App is up to date",
        "Unable to check right now. Please try again.",
        "اپڈیٹ چیک کی جا رہی ہے",
        "ایپ اپ ٹو ڈیٹ ہے",
      )
      .forEach { token ->
        assertTrue("Missing AASANI / modular UI token: $token", html.contains(token))
      }

    // Verify customer renderAppUpdatePage delegates cleanly and exposes zero technical details
    val updatePageStart = html.indexOf("function renderAppUpdatePage()")
    val updatePageEnd = html.indexOf("function requireAdminAuth()")
    assertTrue(updatePageStart > 0 && updatePageEnd > updatePageStart)
    val updatePageBody = html.substring(updatePageStart, updatePageEnd)
    assertTrue(updatePageBody.contains("UpdateStatusSheet"))
    assertFalse("Customer update page must not expose SHA-256", updatePageBody.contains("SHA-256"))
    assertFalse("Customer update page must not expose GitHub URLs", updatePageBody.contains("GitHub"))
    assertFalse("Customer update page must not expose applicationId", updatePageBody.contains("applicationId"))
  }

  @Test
  fun `backend URL config uses BuildConfig as single source of truth, treats Settings as optional override, and purges invalid HTML URLs`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = context.getSharedPreferences("ilmora_native_config_v1", Context.MODE_PRIVATE)
    prefs.edit().clear().commit()

    // 1. Default without override resolves to BuildConfig single source of truth
    val initial = IlmoraConfigStore.loadConfig(context)
    assertEquals(IlmoraConfigStore.DEFAULT_BACKEND_URL, initial.backendBaseUrl)
    assertEquals("", initial.backendBaseUrlOverride)

    val initialJson = JSONObject(IlmoraConfigStore.toJsonString(context))
    assertEquals(IlmoraConfigStore.DEFAULT_BACKEND_URL, initialJson.getString("defaultBackendBaseUrl"))
    assertEquals("", initialJson.getString("backendBaseUrlOverride"))

    // 2. Optional override works when non-empty and resets cleanly when cleared
    IlmoraConfigStore.updateFromJson(
      context,
      JSONObject().put("backendBaseUrlOverride", "https://api.ilmora.pk/").toString(),
    )
    val overridden = IlmoraConfigStore.loadConfig(context)
    assertEquals("https://api.ilmora.pk", overridden.backendBaseUrlOverride)
    assertEquals("https://api.ilmora.pk", overridden.backendBaseUrl)

    IlmoraConfigStore.updateFromJson(
      context,
      JSONObject().put("backendBaseUrlOverride", "").toString(),
    )
    val cleared = IlmoraConfigStore.loadConfig(context)
    assertEquals("", cleared.backendBaseUrlOverride)
    assertEquals(IlmoraConfigStore.DEFAULT_BACKEND_URL, cleared.backendBaseUrl)

    // 3. Stale GitHub web URL in SharedPreferences is purged automatically on loadConfig
    prefs.edit().putString("backend_base_url", "https://github.com/howiearn53-cyber/ILMORA-Technology").commit()
    val migrated = IlmoraConfigStore.loadConfig(context)
    assertEquals("", migrated.backendBaseUrlOverride)
    assertEquals(IlmoraConfigStore.DEFAULT_BACKEND_URL, migrated.backendBaseUrl)
    assertFalse(prefs.contains("backend_base_url"))

    // 4. Rejects non-API / HTML / GitHub / insecure HTTP URLs
    listOf(
        "https://github.com/howiearn53-cyber/ILMORA-Technology",
        "http://api.ilmora.pk",
        "https://example.com/status.html",
        "https://api.ilmora.pk?debug=1",
      )
      .forEach { badUrl ->
        val err =
          runCatching {
            IlmoraConfigStore.updateFromJson(
              context,
              JSONObject().put("backendBaseUrlOverride", badUrl).toString(),
            )
          }
        assertTrue("Expected rejection for $badUrl", err.isFailure)
      }
  }

  @Test
  fun `backend status check, manifest fetch, and JSON parser reject HTML or GitHub web URLs without DOCTYPE JSONException`() =
    runBlocking {
      val backendResultRaw =
        GitHubControlClient.fetchBackendStatus(
          "https://github.com/howiearn53-cyber/ILMORA-Technology",
          "",
        )
      val backendResult = JSONObject(backendResultRaw)
      assertFalse(backendResult.getBoolean("ok"))
      assertFalse(backendResult.getBoolean("configured"))
      assertTrue(backendResult.optBoolean("invalidUrl", false))
      assertFalse(backendResult.getString("message").contains("<!DOCTYPE", ignoreCase = true))

      val manifestFetch =
        UpdateManager.fetchManifest("https://github.com/howiearn53-cyber/ILMORA-Technology")
      assertTrue(manifestFetch.isFailure)
      val fetchErr = manifestFetch.exceptionOrNull()?.message.orEmpty()
      assertFalse(fetchErr.contains("cannot be converted to JSONObject", ignoreCase = true))

      val htmlParseErr =
        runCatching {
          UpdateManager.parseManifestJson(
            body = "<!DOCTYPE html><html><head><title>GitHub</title></head><body>Not JSON</body></html>",
            currentVersionCode = 7,
            currentVersionName = "1.6.0",
          )
        }
      assertTrue(htmlParseErr.isFailure)
      val htmlMsg = htmlParseErr.exceptionOrNull()?.message.orEmpty()
      assertTrue(htmlMsg.contains("HTML", ignoreCase = true))
      assertFalse(htmlMsg.contains("cannot be converted to JSONObject", ignoreCase = true))

      // Public Cloudflare R2 manifest URLs and external release JSON URLs remain valid while private repo pages are rejected
      assertEquals(
        "https://updates.ilmora.pk/aasani/manifest.json",
        IlmoraConfigStore.validateManifestUrl("https://updates.ilmora.pk/aasani/manifest.json"),
      )
      assertEquals(
        "https://github.com/other-org/public-releases/releases/latest/download/version.json",
        IlmoraConfigStore.validateManifestUrl(
          "https://github.com/other-org/public-releases/releases/latest/download/version.json"
        ),
      )
      assertTrue(
        runCatching {
          IlmoraConfigStore.validateManifestUrl(
            "https://raw.githubusercontent.com/howiearn53-cyber/ILMORA-Technology-s/main/version-manifest.json"
          )
        }.isFailure
      )
      assertTrue(
        runCatching {
          IlmoraConfigStore.validateManifestUrl("https://github.com/howiearn53-cyber/ILMORA-Technology")
        }.isFailure
      )
    }

  @Test
  fun `update manager selects signed AASANI or ILMORA APK over unsigned or debug assets`() {
    val assetsWithUnsignedFirst =
      org.json.JSONArray(
        """
        [
          {
            "name": "app-release-unsigned.apk",
            "size": 19000000,
            "browser_download_url": "https://github.com/howiearn53-cyber/ilmora-technologies/releases/download/v1.9.0/app-release-unsigned.apk"
          },
          {
            "name": "aasani.apk",
            "size": 21500000,
            "browser_download_url": "https://github.com/howiearn53-cyber/ilmora-technologies/releases/download/v1.9.0/aasani.apk"
          }
        ]
        """.trimIndent()
      )
    val picked = UpdateManager.selectPreferredApkAsset(assetsWithUnsignedFirst, ".apk")
    assertEquals("aasani.apk", picked?.name)

    val assetsWithVersioned =
      org.json.JSONArray(
        """
        [
          {
            "name": "AASANI-debug.apk",
            "size": 24000000,
            "browser_download_url": "https://github.com/howiearn53-cyber/ilmora-technologies/releases/download/v1.9.0/AASANI-debug.apk"
          },
          {
            "name": "AASANI_v1.9.0.apk",
            "size": 22200000,
            "browser_download_url": "https://github.com/howiearn53-cyber/ilmora-technologies/releases/download/v1.9.0/AASANI_v1.9.0.apk"
          }
        ]
        """.trimIndent()
      )
    val pickedVersioned = UpdateManager.selectPreferredApkAsset(assetsWithVersioned, ".apk")
    assertEquals("AASANI_v1.9.0.apk", pickedVersioned?.name)
  }

  @Test
  fun `apk url validation accepts direct apk assets and rejects zip json and html urls`() {
    assertTrue(
      UpdateManager.isDirectApkAssetUrl(
        "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.7.0/ILMORA_v1.7.0.apk"
      )
    )
    assertTrue(
      UpdateManager.isDirectApkAssetUrl(
        "https://objects.githubusercontent.com/github-production-release-asset/123/ILMORA_v1.7.0.apk?X-Amz-Algorithm=AWS4"
      )
    )
    listOf(
        "https://github.com/howiearn53-cyber/ILMORA-Technology/archive/refs/heads/main.zip",
        "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.7.0/version.json",
        "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/tag/v1.7.0",
        "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.7.0/ILMORA.zip",
        "http://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.7.0/ILMORA_v1.7.0.apk",
      )
      .forEach { badUrl ->
        assertFalse("Must reject non-APK or insecure URL: $badUrl", UpdateManager.isDirectApkAssetUrl(badUrl))
      }
  }

  @Test
  fun `downloadAndVerifyApk reports DownloadPhase and distinguishes verification vs download failures`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()

      // 1. Missing trusted SHA-256 checksum triggers ApkVerificationException -> VERIFICATION_FAILED
      val verPhases = mutableListOf<DownloadPhase>()
      val verRes =
        UpdateManager.downloadAndVerifyApk(
          context = context,
          apkUrl = "https://github.com/howiearn53-cyber/ILMORA-Technology/releases/download/v1.7.0/ILMORA_v1.7.0.apk",
          expectedMinVersionCode = BuildConfig.VERSION_CODE + 1,
          expectedApkSha256 = "",
          requireTrustedChecksum = true,
          onPhaseChanged = { verPhases.add(it) },
          onProgress = {},
        )
      assertTrue(verRes.isFailure)
      assertTrue(verRes.exceptionOrNull() is ApkVerificationException)
      assertEquals(DownloadPhase.VERIFICATION_FAILED, verPhases.lastOrNull())

      // 2. Invalid non-APK URL fails with DOWNLOAD_FAILED
      val dlPhases = mutableListOf<DownloadPhase>()
      val dlRes =
        UpdateManager.downloadAndVerifyApk(
          context = context,
          apkUrl = "https://github.com/howiearn53-cyber/ILMORA-Technology/archive/refs/heads/main.zip",
          expectedMinVersionCode = BuildConfig.VERSION_CODE + 1,
          expectedApkSha256 = "a".repeat(64),
          requireTrustedChecksum = true,
          onPhaseChanged = { dlPhases.add(it) },
          onProgress = {},
        )
      assertTrue(dlRes.isFailure)
      assertFalse(dlRes.exceptionOrNull() is ApkVerificationException)
      assertEquals(DownloadPhase.DOWNLOAD_FAILED, dlPhases.lastOrNull())

      // 3. Verify FileProvider URI creation works for updates cache path
      val updatesDir = java.io.File(context.cacheDir, "updates").apply { mkdirs() }
      val dummyApk = java.io.File(updatesDir, "test_update.apk").apply { writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) }
      val installIntent = UpdateManager.createApkInstallerIntent(context, dummyApk)
      assertEquals("application/vnd.android.package-archive", installIntent.type)
      assertTrue(installIntent.data?.scheme == "content")
      assertTrue(installIntent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

  @Test
  fun `web update buttons use closest delegation and support all download phases`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("index.html").bufferedReader().use { it.readText() }
    assertTrue(
      "Update/Download button click handler must use el.closest(...) so child <span>/<svg> taps start download",
      html.contains("""el.closest("#appUpdateInstallBtn, #inAppUpdateNowBtn, [data-open-update-installer]")"""),
    )
    listOf(
        "starting_download",
        "download_completed",
        "verification_in_progress",
        "verification_failed",
        "download_failed",
        "Retry Download",
      )
      .forEach { stateToken ->
        assertTrue("Missing update state token in index.html: $stateToken", html.contains(stateToken))
      }
  }

  @Test
  fun `http client rejects non-apk content types, html prefixes, and missing zip magic`() {
    assertTrue(IlmoraHttpClient.looksLikeNonBinaryApkContentType("text/html; charset=utf-8"))
    assertTrue(IlmoraHttpClient.looksLikeNonBinaryApkContentType("application/json"))
    assertTrue(IlmoraHttpClient.looksLikeNonBinaryApkContentType("text/plain"))
    assertFalse(IlmoraHttpClient.looksLikeNonBinaryApkContentType("application/vnd.android.package-archive"))
    assertFalse(IlmoraHttpClient.looksLikeNonBinaryApkContentType("application/octet-stream"))

    val htmlBytes = "  <!DOCTYPE html><html><body>404 Not Found</body></html>".toByteArray()
    assertTrue(IlmoraHttpClient.looksLikeHtmlOrTextErrorPrefix(htmlBytes, htmlBytes.size))
    assertFalse(IlmoraHttpClient.isApkZipMagic(htmlBytes, htmlBytes.size))

    val xmlErr = "<?xml version=\"1.0\"?><Error><Code>AccessDenied</Code></Error>".toByteArray()
    assertTrue(IlmoraHttpClient.looksLikeHtmlOrTextErrorPrefix(xmlErr, xmlErr.size))

    val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
    assertFalse(IlmoraHttpClient.looksLikeHtmlOrTextErrorPrefix(zipHeader, zipHeader.size))
    assertTrue(IlmoraHttpClient.isApkZipMagic(zipHeader, zipHeader.size))
  }

  @Test
  fun `update manager produces actionable privacy-clean error messages for download and verification failures`() {
    val msg404 =
      UpdateManager.toUserFriendlyErrorMessage(
        IllegalStateException("GitHub Release 'v1.9.0' (AASANI_v1.9.0.apk) does not exist yet on howiearn53-cyber/ILMORA-Technology-s (HTTP 404)."),
        isVerification = false,
      )
    assertTrue(msg404.contains("HTTP 404"))
    assertFalse(msg404.contains("https://"))

    val msgHtml =
      UpdateManager.toUserFriendlyErrorMessage(
        IllegalStateException("Release download endpoint https://github.com/test returned an HTML/text page instead of an APK."),
        isVerification = false,
      )
    assertTrue(msgHtml.contains("web page", ignoreCase = true))
    assertFalse(msgHtml.contains("https://github.com"))

    val msgSig =
      UpdateManager.toUserFriendlyErrorMessage(
        ApkVerificationException("Signing certificate mismatch for com.aistudio.ilmora.kxmpzq."),
        isVerification = true,
      )
    assertTrue(msgSig.contains("different certificate", ignoreCase = true))
    assertFalse(msgSig.contains("com.aistudio"))

    val msgSha =
      UpdateManager.toUserFriendlyErrorMessage(
        ApkVerificationException("APK SHA-256 checksum verification failed: ${"a".repeat(64)}"),
        isVerification = true,
      )
    assertTrue(msgSha.contains("integrity check failed", ignoreCase = true))
    assertFalse(msgSha.contains("a".repeat(64)))
  }

  @Test
  fun `web update controller sanitizes and surfaces native error messages in UpdateStatusSheet`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("index.html").bufferedReader().use { it.readText() }
    assertTrue(html.contains("sanitizeErrorMessage: function"))
    assertTrue(html.contains("st.errorMessage || t(\"updateDownloadFailedDesc\")"))
    assertTrue(html.contains("st.errorMessage || t(\"updateVerificationFailedDesc\")"))
    assertTrue(html.contains("st.errorMessage || t(\"updateFailedDesc\")"))
  }

  @Test
  fun `asset interceptor serves AASANI logo PNG and PWA assets with correct MIME types and blocks traversal`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    val logoResp =
      IlmoraAssetInterceptor.intercept(
        context,
        Uri.parse("https://appassets.androidplatform.net/assets/icons/aasani-symbol.png"),
      )
    assertNotNull("AASANI logo symbol must resolve cleanly from assets", logoResp)
    assertEquals("image/png", logoResp?.mimeType)
    val logoBytes = logoResp?.data?.use { it.readBytes() } ?: ByteArray(0)
    assertTrue("AASANI logo PNG must be non-empty", logoBytes.size > 100)

    val manifestResp =
      IlmoraAssetInterceptor.intercept(
        context,
        Uri.parse("https://appassets.androidplatform.net/assets/manifest.webmanifest"),
      )
    assertNotNull(manifestResp)
    assertEquals("application/manifest+json", manifestResp?.mimeType)

    val swResp =
      IlmoraAssetInterceptor.intercept(
        context,
        Uri.parse("https://appassets.androidplatform.net/assets/sw.js"),
      )
    assertNotNull(swResp)
    assertEquals("application/javascript", swResp?.mimeType)

    val htmlResp =
      IlmoraAssetInterceptor.intercept(
        context,
        Uri.parse("https://appassets.androidplatform.net/assets/index.html"),
      )
    assertNotNull(htmlResp)
    assertEquals("text/html", htmlResp?.mimeType)

    assertNull(
      "Must reject path traversal",
      IlmoraAssetInterceptor.intercept(
        context,
        Uri.parse("https://appassets.androidplatform.net/assets/../AndroidManifest.xml"),
      ),
    )
    assertNull(
      "Must reject untrusted host",
      IlmoraAssetInterceptor.intercept(
        context,
        Uri.parse("https://evil.example.com/assets/icons/aasani-symbol.png"),
      ),
    )
  }

  @Test
  fun `AASANI reports hub exposes 9 dedicated report categories, fallback logo, and removes duplicate finance report selector`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val html = context.assets.open("index.html").bufferedReader().use { it.readText() }

    listOf(
        "window.__AASANI_LOGO_FALLBACK",
        "icons/aasani-symbol.png",
        "REPORT_CATEGORY_DEFINITIONS",
        "buildActiveCategoryReportModel",
        "exportActiveReportCsv",
        "10. Daily Closing",
        "← Back to Reports Hub",
        "<tfoot>",
        "id: \"sales\"",
        "id: \"purchases\"",
        "id: \"expenses\"",
        "id: \"pnl\"",
        "id: \"orders\"",
        "id: \"delivery\"",
        "id: \"inventory\"",
        "id: \"finance\"",
        "id: \"rider_settlement\"",
      )
      .forEach { token ->
        assertTrue("Missing AASANI reports/logo token in index.html: $token", html.contains(token))
      }

    assertFalse(
      "Duplicate Finance report selector label must be removed",
      html.contains("10. 15 Reports & Closing"),
    )
    assertFalse(
      "Duplicate #finReportTypeSel must be removed from Finance",
      html.contains("finReportTypeSel"),
    )
  }

  @Test
  fun `update manager rejects non-semver brand strings so vAASANI never appears as a version`() {
    assertEquals("1.9.0", UpdateManager.sanitizeSemverVersionName("v1.9.0", "1.0.0"))
    assertEquals("1.9.0", UpdateManager.sanitizeSemverVersionName("AASANI v1.9.0 (Build 10)", "1.0.0"))
    assertEquals("1.0.0", UpdateManager.sanitizeSemverVersionName("AASANI", "1.0.0"))
    assertEquals("1.0.0", UpdateManager.sanitizeSemverVersionName("vAASANI", "1.0.0"))

    val nonSemverRelease =
      UpdateManager.parseGitHubReleaseJson(
        releaseRaw =
          """
          {
            "tag_name": "AASANI",
            "name": "AASANI Latest Release",
            "body": "versionName: vAASANI\nversionCode: 11\napkSha256: ${"c".repeat(64)}",
            "assets": [
              {
                "name": "AASANI_v1.9.0.apk",
                "size": 22500000,
                "browser_download_url": "https://github.com/howiearn53-cyber/ilmora-technologies/releases/download/AASANI/AASANI_v1.9.0.apk"
              }
            ]
          }
          """.trimIndent(),
        currentVersionCode = 10,
        currentVersionName = "1.9.0",
      )
    assertFalse("Brand name must never leak into versionName", nonSemverRelease.versionName.contains("AASANI", ignoreCase = true))
    assertEquals("1.9.0", nonSemverRelease.versionName)

    val taggedTitleRelease =
      UpdateManager.parseGitHubReleaseJson(
        releaseRaw =
          """
          {
            "tag_name": "release-latest",
            "name": "AASANI v2.0.0",
            "body": "versionCode: 11\napkSha256: ${"d".repeat(64)}",
            "assets": [
              {
                "name": "AASANI_v2.0.0.apk",
                "size": 22600000,
                "browser_download_url": "https://github.com/howiearn53-cyber/ilmora-technologies/releases/download/release-latest/AASANI_v2.0.0.apk"
              }
            ]
          }
          """.trimIndent(),
        currentVersionCode = 10,
        currentVersionName = "1.9.0",
      )
    assertEquals("2.0.0", taggedTitleRelease.versionName)
  }

  @Test
  fun `update manager parses root snake_case version-manifest json and enforces semver minimum_supported_version`() {
    val sha = "e".repeat(64)
    val rootManifestJson =
      """
      {
        "app_name": "AASANI",
        "version": "2.1.0",
        "version_code": 12,
        "minimum_supported_version": "2.0.0",
        "minimum_supported_version_code": 11,
        "force_update": false,
        "release_notes": "Major speed & checkout improvements",
        "download_url": "https://github.com/howiearn53-cyber/ILMORA-Technology-s/releases/download/v2.1.0/AASANI_v2.1.0.apk",
        "sha256": "$sha",
        "published_at": "2026-12-15T10:00:00Z"
      }
      """.trimIndent()

    // Current version 1.9.0 (< minimum_supported_version 2.0.0) -> mandatory even when force_update=false
    val parsedBelowMin =
      UpdateManager.parseManifestJson(
        body = rootManifestJson,
        currentVersionCode = 10,
        currentVersionName = "1.9.0",
      )
    assertTrue(parsedBelowMin.updateAvailable)
    assertTrue("Version below minimum_supported_version must force update", parsedBelowMin.mandatory)
    assertEquals(UpdateImportance.MANDATORY, parsedBelowMin.importance)
    assertEquals("2.1.0", parsedBelowMin.versionName)
    assertEquals(12, parsedBelowMin.versionCode)
    assertEquals("2.0.0", parsedBelowMin.minSupportedVersionName)
    assertEquals(sha, parsedBelowMin.apkSha256)
    assertEquals("2026-12-15T10:00:00Z", parsedBelowMin.releaseDate)
    assertEquals(
      "https://github.com/howiearn53-cyber/ILMORA-Technology-s/releases/download/v2.1.0/AASANI_v2.1.0.apk",
      parsedBelowMin.apkDownloadUrl,
    )

    // Current version 2.0.0 (>= minimum_supported_version 2.0.0) with force_update=false -> optional
    val parsedAtMin =
      UpdateManager.parseManifestJson(
        body = rootManifestJson,
        currentVersionCode = 11,
        currentVersionName = "2.0.0",
      )
    assertTrue(parsedAtMin.updateAvailable)
    assertFalse("Version meeting minimum_supported_version should remain optional when force_update=false", parsedAtMin.mandatory)
  }

  @Test
  fun `update manager extracts semver from apk filename when tag_name and title omit semver`() {
    assertEquals("1.9.0", UpdateManager.sanitizeSemverVersionName("AASANI_v1.9.0.apk", "1.0.0"))
    val sha = "f".repeat(64)
    val releaseWithBrandOnlyTagAndTitle =
      UpdateManager.parseGitHubReleaseJson(
        releaseRaw =
          """
          {
            "tag_name": "AASANI",
            "name": "New Production Release",
            "published_at": "2026-12-10T05:52:07Z",
            "body": "versionCode: 11",
            "assets": [
              {
                "name": "AASANI_v2.0.0.apk",
                "size": 22753976,
                "digest": "sha256:$sha",
                "browser_download_url": "https://github.com/howiearn53-cyber/ILMORA-Technology-s/releases/download/AASANI/AASANI_v2.0.0.apk"
              }
            ]
          }
          """.trimIndent(),
        currentVersionCode = 10,
        currentVersionName = "1.9.0",
      )
    assertTrue(releaseWithBrandOnlyTagAndTitle.updateAvailable)
    assertEquals("2.0.0", releaseWithBrandOnlyTagAndTitle.versionName)
    assertEquals(11, releaseWithBrandOnlyTagAndTitle.versionCode)
    assertEquals(sha, releaseWithBrandOnlyTagAndTitle.apkSha256)
  }

  @Test
  fun `requiresMinVersionLock only locks app when below minimumSupportedVersion and failed checks never block normal usage`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val sha = "a".repeat(64)

      // 1. force_update=true while version >= minimum_supported_version => mandatory=true, requiresMinVersionLock=false
      val forceWithoutMinLock =
        UpdateManager.parseManifestJson(
          body =
            """
            {
              "app_name": "AASANI",
              "version": "2.0.0",
              "version_code": 11,
              "minimum_supported_version": "1.9.0",
              "minimum_supported_version_code": 10,
              "force_update": true,
              "download_url": "https://updates.ilmora.pk/releases/2.0.0/AASANI.apk",
              "sha256": "$sha"
            }
            """.trimIndent(),
          currentVersionCode = 10,
          currentVersionName = "1.9.0",
        )
      assertTrue(forceWithoutMinLock.mandatory)
      assertFalse(forceWithoutMinLock.requiresMinVersionLock)

      // 2. Below minimum_supported_version => both mandatory=true and requiresMinVersionLock=true
      val belowMinLocked =
        UpdateManager.parseManifestJson(
          body =
            """
            {
              "app_name": "AASANI",
              "version": "2.1.0",
              "version_code": 12,
              "minimum_supported_version": "2.0.0",
              "minimum_supported_version_code": 11,
              "force_update": false,
              "download_url": "https://updates.ilmora.pk/releases/2.1.0/AASANI.apk",
              "sha256": "$sha"
            }
            """.trimIndent(),
          currentVersionCode = 10,
          currentVersionName = "1.9.0",
        )
      assertTrue(belowMinLocked.mandatory)
      assertTrue(belowMinLocked.requiresMinVersionLock)

      // 3. When private repo has no R2 manifest or backend configured, checkForUpdates fails gracefully without blocking app
      context.getSharedPreferences("ilmora_native_config_v1", Context.MODE_PRIVATE).edit().clear().commit()
      val checkResult = UpdateManager.checkForUpdates(context)
      if (IlmoraConfigStore.DEFAULT_MANIFEST_URL.isEmpty() && IlmoraConfigStore.DEFAULT_BACKEND_URL.isEmpty()) {
        assertTrue(checkResult.isFailure)
        val errMsg = checkResult.exceptionOrNull()?.message.orEmpty()
        assertFalse(errMsg.contains("<!DOCTYPE", ignoreCase = true))
        assertTrue(errMsg.contains("R2", ignoreCase = true) || errMsg.contains("internet", ignoreCase = true))
      }

      val html = context.assets.open("index.html").bufferedReader().use { it.readText() }
      assertTrue(html.contains("requiresMinVersionLock: !!upd.requiresMinVersionLock"))
      assertTrue(html.contains("hideCloseBtn: !!(st.requiresMinVersionLock || st.isBusyDownload)"))
    }

  @Test
  fun `main activity renders webview host`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("ilmora_webview").assertIsDisplayed()
  }
}

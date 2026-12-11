package com.example

import okhttp3.OkHttpClient
import okhttp3.Response
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * Shared OkHttpClient and GitHub API HTTP helpers used across
 * UpdateManager, GitHubControlClient, and OtpGatewayClient.
 */
object IlmoraHttpClient {
  val userAgent: String
    get() = "AASANI-Android/${BuildConfig.VERSION_NAME}"

  val shared: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(120, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .build()
  }

  val downloadClient: OkHttpClient by lazy {
    shared.newBuilder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(120, TimeUnit.SECONDS)
      .callTimeout(10, TimeUnit.MINUTES)
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .build()
  }

  /**
   * Formats HTTP 401/403/429 GitHub responses cleanly, surfacing rate-limit reset wait times
   * when unauthenticated clients hit api.github.com quota.
   */
  fun formatGitHubHttpError(response: Response, rawBody: String = ""): String {
    val code = response.code
    val jsonMsg =
      runCatching { JSONObject(rawBody).optString("message", "").trim() }.getOrNull().orEmpty()
    val remaining = response.header("X-RateLimit-Remaining")?.trim()
    val resetEpochSec = response.header("X-RateLimit-Reset")?.trim()?.toLongOrNull()
    val retryAfterSec = response.header("Retry-After")?.trim()?.toLongOrNull()

    val isRateLimit =
      code == 429 ||
        (code == 403 &&
          (remaining == "0" ||
            jsonMsg.contains("rate limit", ignoreCase = true) ||
            jsonMsg.contains("abuse", ignoreCase = true)))

    if (isRateLimit) {
      val waitSec =
        when {
          retryAfterSec != null && retryAfterSec > 0 -> retryAfterSec
          resetEpochSec != null -> max(1L, resetEpochSec - (System.currentTimeMillis() / 1000L))
          else -> null
        }
      val waitHint =
        if (waitSec != null) {
          val mins = (waitSec + 59L) / 60L
          " Try again in ~$mins min."
        } else {
          " Please wait a few minutes and try again."
        }
      return "GitHub API rate limit exceeded (HTTP $code).$waitHint"
    }

    if (code == 401 || code == 403) {
      return "Remote endpoint rejected the request (HTTP $code). For private repositories, configure the public Cloudflare R2 manifest or Secure Backend."
    }

    return jsonMsg.ifBlank { "GitHub API returned HTTP $code." }
  }

  fun looksLikeHtmlResponse(rawBody: String, contentType: String? = null): Boolean {
    val ct = contentType?.lowercase(java.util.Locale.US).orEmpty()
    if (ct.contains("text/html") || ct.contains("application/xhtml")) return true
    val trimmed = rawBody.trimStart()
    if (trimmed.isEmpty()) return false
    return trimmed.startsWith("<!doctype", ignoreCase = true) ||
      trimmed.startsWith("<html", ignoreCase = true) ||
      trimmed.startsWith("<head", ignoreCase = true) ||
      trimmed.startsWith("<body", ignoreCase = true)
  }

  fun looksLikeNonBinaryApkContentType(contentType: String?): Boolean {
    val ct = contentType?.trim()?.lowercase(java.util.Locale.US).orEmpty()
    if (ct.isEmpty()) return false
    return ct.contains("text/html") ||
      ct.contains("application/xhtml") ||
      ct.contains("text/plain") ||
      ct.contains("application/json") ||
      ct.contains("application/xml") ||
      ct.contains("text/xml") ||
      ct.contains("application/javascript") ||
      ct.contains("text/javascript")
  }

  fun looksLikeHtmlOrTextErrorPrefix(bytes: ByteArray, length: Int): Boolean {
    val sampleLen = length.coerceAtMost(256)
    if (sampleLen <= 0) return false
    val text = String(bytes, 0, sampleLen, Charsets.UTF_8).trimStart()
    if (text.isEmpty()) return false
    return text.startsWith("<!doctype", ignoreCase = true) ||
      text.startsWith("<html", ignoreCase = true) ||
      text.startsWith("<head", ignoreCase = true) ||
      text.startsWith("<body", ignoreCase = true) ||
      text.startsWith("<?xml", ignoreCase = true) ||
      text.startsWith("<error", ignoreCase = true) ||
      text.startsWith("{")
  }

  fun isApkZipMagic(bytes: ByteArray, length: Int): Boolean {
    return length >= 4 &&
      bytes[0] == 0x50.toByte() &&
      bytes[1] == 0x4B.toByte() &&
      bytes[2] == 0x03.toByte() &&
      bytes[3] == 0x04.toByte()
  }

  fun parseJsonObjectSafe(
    rawBody: String,
    contentType: String? = null,
    contextLabel: String = "API response",
  ): JSONObject {
    val trimmed = rawBody.trim()
    if (looksLikeHtmlResponse(trimmed, contentType)) {
      error(
        "$contextLabel returned an HTML web page instead of JSON. Use a valid HTTPS API endpoint rather than a website or GitHub repository page."
      )
    }
    if (trimmed.isEmpty()) {
      error("$contextLabel returned an empty response.")
    }
    return runCatching { JSONObject(trimmed) }
      .getOrElse {
        error("$contextLabel did not return valid JSON.")
      }
  }
}

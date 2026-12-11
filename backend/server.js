"use strict";

const http = require("http");
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");

const PORT = Number(process.env.PORT || 8787);
const ILMORA_VERSION_NAME = "1.9.0";
const ILMORA_VERSION_CODE = 10;
const GITHUB_OWNER = validateGitHubSegment(process.env.GITHUB_OWNER || "howiearn53-cyber");
const GITHUB_REPO = validateGitHubSegment(process.env.GITHUB_REPO || "ILMORA-Technology-s");
const GITHUB_DEFAULT_BRANCH = (process.env.GITHUB_DEFAULT_BRANCH || "main").trim();
const GITHUB_TOKEN = (process.env.GITHUB_TOKEN || "").trim();
const ILMORA_ADMIN_SECRET = (process.env.ILMORA_ADMIN_SECRET || "").trim();
const FIXED_ADMIN_USERNAME = "admin";
const ILMORA_ADMIN_PASSWORD_HASH = (process.env.ILMORA_ADMIN_PASSWORD_HASH || "").trim();
const ADMIN_SESSION_SIGNING_KEY = (process.env.ILMORA_ADMIN_SESSION_SECRET || "").trim()
  ? crypto.createHash("sha256").update(process.env.ILMORA_ADMIN_SESSION_SECRET).digest()
  : crypto.randomBytes(32);
const ADMIN_TOKEN_TTL_MS = 8 * 60 * 60 * 1000;
const EXPECTED_PACKAGE_ID = (process.env.EXPECTED_PACKAGE_ID || "com.aistudio.ilmora.kxmpzq").trim();
const EXPECTED_SIGNING_SHA256 = (process.env.EXPECTED_SIGNING_SHA256 || "").trim().toUpperCase();
const UPDATE_MANIFEST_URL = (process.env.UPDATE_MANIFEST_URL || "").trim();
const ALLOWED_ORIGINS = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

const DATA_DIR = path.resolve(__dirname, "data");
const RELEASES_FILE = path.join(DATA_DIR, "releases.json");
const TELEMETRY_FILE = path.join(DATA_DIR, "telemetry.json");
const SHOPPING_LISTS_FILE = path.join(DATA_DIR, "shopping_lists.json");
const ADMIN_AUTH_FILE = path.join(DATA_DIR, "admin_auth.json");
const MAX_JSON_BODY_BYTES = 2 * 1024 * 1024; // 2 MB for file commits & JSON calls
const MAX_APK_UPLOAD_BYTES = 120 * 1024 * 1024; // 120 MB APK binary cap
const revokedAdminSessionIds = new Set();
const adminLoginAttempts = new Map();

// Critical repository files blocked from automated in-app writes
const PROTECTED_PATH_PATTERNS = [
  /^\.git(\/|$)/i,
  /\.jks$/i,
  /\.keystore$/i,
  /debug\.keystore/i,
  /local\.properties$/i,
  /(^|\/)\.env($|\.)/i,
  /google-services\.json$/i,
  /signingConfigs/i,
];

function validateGitHubSegment(value) {
  const clean = String(value || "").trim();
  if (!clean || !/^[A-Za-z0-9._-]+$/.test(clean) || clean === "." || clean === "..") {
    throw new Error("Invalid GitHub repository owner or name.");
  }
  return clean;
}

function normalizeRepoPath(rawPath) {
  const normalized = path.posix
    .normalize(String(rawPath || "").replace(/\\/g, "/"))
    .replace(/^\/+/, "");
  if (
    !normalized ||
    normalized === "." ||
    normalized.startsWith("..") ||
    normalized.includes("\0") ||
    normalized.includes("/../")
  ) {
    throw new Error("Invalid repository file path.");
  }
  return normalized;
}

function isProtectedRepoPath(repoPath) {
  return PROTECTED_PATH_PATTERNS.some((rx) => rx.test(repoPath));
}

function sha256Hex(bufferOrString) {
  return crypto.createHash("sha256").update(bufferOrString).digest("hex");
}

function sanitizeSemverVersionName(raw, fallback = "") {
  const clean = String(raw || "").trim();
  if (!clean) return fallback;
  const match = clean.match(/(?:^|[^0-9a-z.])v?(\d+\.\d+(?:\.\d+)?(?:-[0-9a-z.-]+)?)(?=$|\.(?:apk|zip|json|sha256)\b|[^0-9a-z.-])/i);
  return (match && match[1] ? match[1].trim() : "") || fallback;
}

function verifyAdminHeader(req) {
  if (!ILMORA_ADMIN_SECRET) {
    return {
      ok: false,
      status: 503,
      message: "ILMORA_ADMIN_SECRET is not configured on the backend server.",
    };
  }
  const provided = String(req.headers["x-ilmora-admin-secret"] || "").trim();
  if (!provided) {
    return {
      ok: false,
      status: 401,
      message: "Missing X-Ilmora-Admin-Secret header.",
    };
  }
  const expectedDigest = crypto.createHash("sha256").update(ILMORA_ADMIN_SECRET).digest();
  const providedDigest = crypto.createHash("sha256").update(provided).digest();
  if (!crypto.timingSafeEqual(expectedDigest, providedDigest)) {
    return {
      ok: false,
      status: 403,
      message: "Invalid Admin backend authorization secret.",
    };
  }
  return { ok: true };
}

function ensureDataFiles() {
  if (!fs.existsSync(DATA_DIR)) {
    fs.mkdirSync(DATA_DIR, { recursive: true });
  }
  if (!fs.existsSync(RELEASES_FILE)) {
    fs.writeFileSync(RELEASES_FILE, JSON.stringify({ releases: [] }, null, 2));
  }
  if (!fs.existsSync(TELEMETRY_FILE)) {
    fs.writeFileSync(
      TELEMETRY_FILE,
      JSON.stringify({ versionCounts: {}, totalChecks: 0, latestReportedVersion: "" }, null, 2)
    );
  }
  if (!fs.existsSync(SHOPPING_LISTS_FILE)) {
    fs.writeFileSync(SHOPPING_LISTS_FILE, JSON.stringify({ accounts: {} }, null, 2));
  }
}

function readReleasesStore() {
  ensureDataFiles();
  try {
    const parsed = JSON.parse(fs.readFileSync(RELEASES_FILE, "utf8"));
    return Array.isArray(parsed.releases) ? parsed : { releases: [] };
  } catch {
    return { releases: [] };
  }
}

function writeReleasesStore(storeObj) {
  ensureDataFiles();
  const tmp = `${RELEASES_FILE}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(storeObj, null, 2));
  fs.renameSync(tmp, RELEASES_FILE);
}

function readTelemetryStore() {
  ensureDataFiles();
  try {
    return JSON.parse(fs.readFileSync(TELEMETRY_FILE, "utf8"));
  } catch {
    return { versionCounts: {}, totalChecks: 0 };
  }
}

function writeTelemetryStore(obj) {
  ensureDataFiles();
  const tmp = `${TELEMETRY_FILE}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(obj, null, 2));
  fs.renameSync(tmp, TELEMETRY_FILE);
}

function readShoppingListsStore() {
  ensureDataFiles();
  try {
    const parsed = JSON.parse(fs.readFileSync(SHOPPING_LISTS_FILE, "utf8"));
    return parsed && typeof parsed.accounts === "object" && parsed.accounts ? parsed : { accounts: {} };
  } catch {
    return { accounts: {} };
  }
}

function writeShoppingListsStore(obj) {
  ensureDataFiles();
  const tmp = `${SHOPPING_LISTS_FILE}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(obj, null, 2));
  fs.renameSync(tmp, SHOPPING_LISTS_FILE);
}

function hashPasswordScrypt(password) {
  const salt = crypto.randomBytes(16).toString("hex");
  const derived = crypto.scryptSync(String(password || ""), salt, 64).toString("hex");
  return `scrypt$${salt}$${derived}`;
}

function verifyPasswordScrypt(password, storedHash) {
  const parts = String(storedHash || "").split("$");
  if (parts.length !== 3 || parts[0] !== "scrypt" || !parts[1] || !parts[2]) {
    return false;
  }
  const expectedBuf = Buffer.from(parts[2], "hex");
  const derivedBuf = crypto.scryptSync(String(password || ""), parts[1], 64);
  if (expectedBuf.length !== derivedBuf.length || expectedBuf.length === 0) {
    return false;
  }
  return crypto.timingSafeEqual(expectedBuf, derivedBuf);
}

function validateAdminPasswordInput(password) {
  const pwd = String(password || "");
  if (pwd.trim().length === 0) {
    return { ok: false, message: "Admin password cannot be empty or whitespace only." };
  }
  if (pwd.length < 6) {
    return { ok: false, message: "Admin password must be at least 6 characters long." };
  }
  if (pwd.length > 128) {
    return { ok: false, message: "Admin password must be 128 characters or fewer." };
  }
  return { ok: true, password: pwd };
}

function readAdminAuthStore() {
  ensureDataFiles();
  if (!fs.existsSync(ADMIN_AUTH_FILE)) {
    return null;
  }
  try {
    const parsed = JSON.parse(fs.readFileSync(ADMIN_AUTH_FILE, "utf8"));
    if (!parsed || !parsed.passwordHash) return null;
    // Safe backward-compatible migration: normalize any legacy admin username to fixed "admin" without resetting password
    if (String(parsed.username || "").trim().toLowerCase() !== FIXED_ADMIN_USERNAME) {
      const migrated = Object.assign({}, parsed, {
        username: FIXED_ADMIN_USERNAME,
        migratedFromUsername: parsed.username || "",
        updatedAt: parsed.updatedAt || new Date().toISOString(),
      });
      writeAdminAuthStore(migrated);
      return migrated;
    }
    return parsed;
  } catch {
    return null;
  }
}

function writeAdminAuthStore(obj) {
  ensureDataFiles();
  const tmp = `${ADMIN_AUTH_FILE}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(obj, null, 2));
  fs.renameSync(tmp, ADMIN_AUTH_FILE);
}

function getEffectiveAdminCredentialRecord() {
  if (ILMORA_ADMIN_PASSWORD_HASH.startsWith("scrypt$")) {
    return {
      username: FIXED_ADMIN_USERNAME,
      fullName: "ILMORA Admin",
      passwordHash: ILMORA_ADMIN_PASSWORD_HASH,
      tokenVersion: 1,
      envManaged: true,
    };
  }
  const stored = readAdminAuthStore();
  if (stored && stored.passwordHash) {
    return {
      username: FIXED_ADMIN_USERNAME,
      fullName: stored.fullName || "ILMORA Admin",
      passwordHash: stored.passwordHash,
      tokenVersion: Math.max(1, Number(stored.tokenVersion) || 1),
      envManaged: false,
    };
  }
  return null;
}

function signAdminSessionToken(username, tokenVersion = 1) {
  const now = Date.now();
  const payload = {
    sub: FIXED_ADMIN_USERNAME,
    role: "admin",
    ver: Math.max(1, Number(tokenVersion) || 1),
    jti: crypto.randomBytes(16).toString("hex"),
    iat: now,
    exp: now + ADMIN_TOKEN_TTL_MS,
  };
  const payloadB64 = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  const sigB64 = crypto
    .createHmac("sha256", ADMIN_SESSION_SIGNING_KEY)
    .update(payloadB64)
    .digest("base64url");
  return { token: `${payloadB64}.${sigB64}`, expiresAt: new Date(payload.exp).toISOString(), payload };
}

function verifyAdminBearerToken(req) {
  const authHeader = String(req.headers.authorization || "").trim();
  if (!authHeader.startsWith("Bearer ")) {
    return { ok: false, status: 401, message: "Missing Admin Authorization Bearer token." };
  }
  const token = authHeader.slice(7).trim();
  const parts = token.split(".");
  if (parts.length !== 2 || !parts[0] || !parts[1]) {
    return { ok: false, status: 401, message: "Invalid Admin session token format." };
  }
  const expectedSig = crypto
    .createHmac("sha256", ADMIN_SESSION_SIGNING_KEY)
    .update(parts[0])
    .digest("base64url");
  const expectedBuf = Buffer.from(expectedSig, "utf8");
  const providedBuf = Buffer.from(parts[1], "utf8");
  if (expectedBuf.length !== providedBuf.length || !crypto.timingSafeEqual(expectedBuf, providedBuf)) {
    return { ok: false, status: 401, message: "Invalid Admin session token signature." };
  }
  try {
    const payload = JSON.parse(Buffer.from(parts[0], "base64url").toString("utf8"));
    if (
      !payload ||
      payload.role !== "admin" ||
      String(payload.sub || "").toLowerCase() !== FIXED_ADMIN_USERNAME ||
      !payload.jti ||
      !payload.exp
    ) {
      return { ok: false, status: 401, message: "Invalid Admin session claims." };
    }
    if (Date.now() > Number(payload.exp)) {
      return { ok: false, status: 401, message: "Admin session expired. Please sign in again." };
    }
    if (revokedAdminSessionIds.has(payload.jti)) {
      return { ok: false, status: 401, message: "Admin session has been signed out." };
    }
    const active = getEffectiveAdminCredentialRecord();
    if (active && Number(payload.ver || 1) !== Number(active.tokenVersion || 1)) {
      return { ok: false, status: 401, message: "Admin session invalidated by password change. Please sign in again." };
    }
    return { ok: true, payload };
  } catch {
    return { ok: false, status: 401, message: "Malformed Admin session payload." };
  }
}

function checkLoginRateLimit(key) {
  const now = Date.now();
  const entry = adminLoginAttempts.get(key);
  if (!entry || now - entry.windowStart > 5 * 60 * 1000) {
    return { allowed: true };
  }
  if (entry.count >= 5) {
    const retryAfterMs = 5 * 60 * 1000 - (now - entry.windowStart);
    return { allowed: false, retryAfterMs, retryAfterSeconds: Math.max(1, Math.ceil(retryAfterMs / 1000)) };
  }
  return { allowed: true };
}

function recordFailedLoginAttempt(key) {
  const now = Date.now();
  const entry = adminLoginAttempts.get(key);
  if (!entry || now - entry.windowStart > 5 * 60 * 1000) {
    adminLoginAttempts.set(key, { count: 1, windowStart: now });
  } else {
    entry.count += 1;
  }
}

function clearLoginAttempts(key) {
  adminLoginAttempts.delete(key);
}

function mergeCustomerShoppingLists(remoteLists, clientLists, deletedIds) {
  const deletedSet = new Set((Array.isArray(deletedIds) ? deletedIds : []).map((id) => String(id || "")));
  const byId = new Map();
  const ingest = (arr) => {
    if (!Array.isArray(arr)) return;
    for (const raw of arr) {
      if (!raw || !raw.id) continue;
      const id = String(raw.id);
      if (deletedSet.has(id)) continue;
      const existing = byId.get(id);
      const nextTime = Date.parse(raw.updatedAt || raw.createdAt || "") || 0;
      const prevTime = existing ? (Date.parse(existing.updatedAt || existing.createdAt || "") || 0) : -1;
      if (!existing || nextTime >= prevTime) {
        byId.set(id, raw);
      }
    }
  };
  ingest(remoteLists);
  ingest(clientLists);
  return Array.from(byId.values()).sort((a, b) => {
    const tb = Date.parse(b.updatedAt || b.createdAt || "") || 0;
    const ta = Date.parse(a.updatedAt || a.createdAt || "") || 0;
    return tb - ta;
  });
}

function applyCors(req, res) {
  const origin = req.headers.origin;
  if (origin && ALLOWED_ORIGINS.includes(origin)) {
    res.setHeader("Access-Control-Allow-Origin", origin);
    res.setHeader("Vary", "Origin");
    res.setHeader(
      "Access-Control-Allow-Headers",
      "Content-Type, Authorization, X-Ilmora-Admin-Secret, X-Ilmora-Version-Name, X-Ilmora-Version-Code, X-Ilmora-Release-Tag, X-Ilmora-Release-Title, X-Ilmora-Release-Notes, X-Ilmora-Importance, X-Ilmora-Mandatory, X-Ilmora-Min-Version, X-Ilmora-Expected-Sha256, X-Ilmora-Package-Id, X-Ilmora-Signing-Sha256, X-Ilmora-Apk-Filename, X-Ilmora-Admin-Id"
    );
    res.setHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  }
}

function sendJson(req, res, statusCode, payload) {
  applyCors(req, res);
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
  });
  res.end(body);
}

function readBodyBuffer(req, maxBytes) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        reject(new Error(`Payload exceeds ${maxBytes} bytes limit.`));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => resolve(Buffer.concat(chunks)));
    req.on("error", reject);
  });
}

async function githubFetch(urlStr, options = {}) {
  const parsed = new URL(urlStr);
  if (
    parsed.protocol !== "https:" ||
    (parsed.hostname !== "api.github.com" && parsed.hostname !== "uploads.github.com")
  ) {
    throw new Error("Blocked non-GitHub API host.");
  }
  const headers = Object.assign(
    {
      Accept: "application/vnd.github+json",
      "X-GitHub-Api-Version": "2022-11-28",
      "User-Agent": `ILMORA-Secure-Backend/${ILMORA_VERSION_NAME}`,
    },
    options.headers || {}
  );
  if (GITHUB_TOKEN) {
    headers.Authorization = `Bearer ${GITHUB_TOKEN}`;
  }
  const resp = await fetch(parsed.toString(), {
    method: options.method || "GET",
    headers,
    body: options.body,
  });
  const text = await resp.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = null;
  }
  return { ok: resp.ok, status: resp.status, json, text };
}

function verifyApkBufferBasics(apkBuffer, expectedSha256, expectedCode) {
  if (!Buffer.isBuffer(apkBuffer) || apkBuffer.length < 100 * 1024) {
    throw new Error("APK file is missing or too small (<100 KB).");
  }
  if (
    apkBuffer[0] !== 0x50 ||
    apkBuffer[1] !== 0x4b ||
    apkBuffer[2] !== 0x03 ||
    apkBuffer[3] !== 0x04
  ) {
    throw new Error("Uploaded file is not a valid Android APK/ZIP archive.");
  }
  const actualSha = sha256Hex(apkBuffer).toLowerCase();
  const cleanExpected = String(expectedSha256 || "").trim().toLowerCase();
  if (!/^[a-f0-9]{64}$/.test(cleanExpected)) {
    throw new Error("Valid 64-character expected APK SHA-256 checksum is required.");
  }
  if (actualSha !== cleanExpected) {
    throw new Error(`Uploaded APK SHA-256 mismatch (expected ${cleanExpected}, got ${actualSha}).`);
  }
  if (!Number.isInteger(expectedCode) || expectedCode < 1) {
    throw new Error("Increasing integer versionCode is required.");
  }
  return actualSha;
}

async function handleRequest(req, res) {
  applyCors(req, res);
  if (req.method === "OPTIONS") {
    res.writeHead(204);
    res.end();
    return;
  }

  const reqUrl = new URL(req.url, `http://${req.headers.host || "localhost"}`);
  const pathname = reqUrl.pathname;

  try {
    if (req.method === "GET" && pathname === "/health") {
      return sendJson(req, res, 200, {
        ok: true,
        service: "ILMORA Secure GitHub & Release Backend",
        version: ILMORA_VERSION_NAME,
        versionCode: ILMORA_VERSION_CODE,
        repository: `${GITHUB_OWNER}/${GITHUB_REPO}`,
        expectedPackageId: EXPECTED_PACKAGE_ID,
        githubTokenConfigured: Boolean(GITHUB_TOKEN),
        updateManifestConfigured: Boolean(UPDATE_MANIFEST_URL),
        adminSecretConfigured: Boolean(ILMORA_ADMIN_SECRET),
        writeOperationsReady: Boolean(GITHUB_TOKEN && ILMORA_ADMIN_SECRET),
      });
    }

    if (req.method === "GET" && pathname === "/api/updates/latest") {
      const store = readReleasesStore();
      const latestLocal = store.releases[0] || null;

      if (UPDATE_MANIFEST_URL && UPDATE_MANIFEST_URL.startsWith("https://")) {
        try {
          const r2Res = await fetch(UPDATE_MANIFEST_URL, {
            headers: {
              Accept: "application/json",
              "User-Agent": `ILMORA-Secure-Backend/${ILMORA_VERSION_NAME}`,
            },
          });
          if (r2Res.ok) {
            const mf = await r2Res.json();
            if (mf && typeof mf === "object" && (mf.version || mf.versionName) && (mf.download_url || mf.apkDownloadUrl || mf.apkUrl)) {
              const r2Semver = sanitizeSemverVersionName(mf.version || mf.versionName, ILMORA_VERSION_NAME);
              const r2Code = Number(mf.version_code || mf.versionCode || 0);
              const r2MinCode = Number(
                mf.minimum_supported_version_code ||
                  (typeof mf.minimumSupportedVersion === "number" ? mf.minimumSupportedVersion : 0) ||
                  (typeof mf.minimum_supported_version === "number" ? mf.minimum_supported_version : 0) ||
                  1
              );
              const r2MinVersion =
                typeof mf.minimum_supported_version === "string"
                  ? sanitizeSemverVersionName(mf.minimum_supported_version, "1.0.0")
                  : "1.0.0";
              const r2Force = Boolean(mf.force_update || mf.mandatoryUpdate || mf.mandatory);
              const r2Url = String(mf.download_url || mf.apkDownloadUrl || mf.apkUrl || "").trim();
              const r2Sha = String(mf.sha256 || mf.apkSha256 || "").trim().toLowerCase();
              const r2Notes = String(mf.release_notes || mf.releaseNotes || "").trim();
              const r2PublishedAt = String(mf.published_at || mf.publishedAt || "").trim();
              return sendJson(req, res, 200, {
                ok: true,
                source: "cloudflare_r2_manifest",
                app_name: "AASANI",
                version: r2Semver,
                version_code: r2Code,
                minimum_supported_version: r2MinVersion,
                minimum_supported_version_code: r2MinCode,
                force_update: r2Force,
                release_notes: r2Notes,
                download_url: r2Url,
                published_at: r2PublishedAt,
                releaseTag: mf.releaseTag || `v${r2Semver}`,
                releaseTitle: mf.releaseTitle || `AASANI v${r2Semver} (Build ${r2Code})`,
                versionName: r2Semver,
                versionCode: r2Code,
                minimumSupportedVersion: r2MinCode,
                mandatoryUpdate: r2Force,
                importance: mf.importance || (r2Force ? "mandatory" : "optional"),
                releaseNotes: r2Notes,
                releaseDate: String(r2PublishedAt || mf.releaseDate || "").slice(0, 10),
                apkDownloadUrl: r2Url,
                apkUrl: r2Url,
                apkSizeBytes: Number(mf.apkSizeBytes || 0),
                apkSha256: r2Sha,
                sha256: r2Sha,
                applicationName: "AASANI",
                packageName: EXPECTED_PACKAGE_ID,
                packageId: EXPECTED_PACKAGE_ID,
                mandatory: r2Force,
                signingSha256: String(mf.signingSha256 || EXPECTED_SIGNING_SHA256 || ""),
              });
            }
          }
        } catch {
          // Fall through to authenticated private GitHub Releases / local cache
        }
      }

      // Refresh against authenticated GitHub Releases API (supports private repo when GITHUB_TOKEN is set)
      const ghResp = await githubFetch(
        `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases/latest`
      );
      if (ghResp.ok && ghResp.json) {
        const rel = ghResp.json;
        const assets = Array.isArray(rel.assets) ? rel.assets : [];
        const apkAssets = assets.filter((a) =>
          String(a.name || "").toLowerCase().endsWith(".apk")
        );
        apkAssets.sort((a, b) => {
          const score = (item) => {
            const low = String(item.name || "").toLowerCase();
            let s = 0;
            if (!low.includes("unsigned") && !low.includes("-debug") && !low.includes("_debug")) s += 100;
            if (
              low === "aasani.apk" ||
              low === "aasani-latest.apk" ||
              low.startsWith("aasani_v") ||
              low.startsWith("aasani-v") ||
              low.startsWith("ilmora_v") ||
              low.startsWith("ilmora-v") ||
              low === "ilmora.apk"
            ) s += 20;
            return s;
          };
          return score(b) - score(a);
        });
        const apkAsset = apkAssets[0] || null;
        const manifestAsset = assets.find((a) => {
          const n = String(a.name || "").toLowerCase();
          return n === "version-manifest.json" || n === "version.json" || n === "ilmora-version.json" || n === "manifest.json";
        });
        let manifestJson = null;
        if (manifestAsset && String(manifestAsset.browser_download_url || "").startsWith("https://")) {
          try {
            const mfRes = await fetch(manifestAsset.browser_download_url, {
              headers: { "User-Agent": `ILMORA-Secure-Backend/${ILMORA_VERSION_NAME}` },
            });
            if (mfRes.ok) manifestJson = await mfRes.json();
          } catch {
            manifestJson = null;
          }
        }
        if (!manifestJson && GITHUB_TOKEN) {
          try {
            const contentsRes = await githubFetch(
              `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/contents/version-manifest.json?ref=${encodeURIComponent(GITHUB_DEFAULT_BRANCH)}`
            );
            if (contentsRes.ok && contentsRes.json && contentsRes.json.content) {
              manifestJson = JSON.parse(
                Buffer.from(String(contentsRes.json.content).replace(/\s+/g, ""), "base64").toString("utf8")
              );
            }
          } catch {
            manifestJson = null;
          }
        }
        const matchedLocal = store.releases.find((r) => r.releaseTag === rel.tag_name) || latestLocal;
        const rawDigest = String((apkAsset && apkAsset.digest) || "").replace(/^sha256:/i, "");
        const resolvedSemver =
          sanitizeSemverVersionName(manifestJson && (manifestJson.version || manifestJson.versionName), "") ||
          sanitizeSemverVersionName(matchedLocal && matchedLocal.versionName, "") ||
          sanitizeSemverVersionName(rel.tag_name, "") ||
          sanitizeSemverVersionName(rel.name, "") ||
          sanitizeSemverVersionName(apkAsset && apkAsset.name, "") ||
          ILMORA_VERSION_NAME;
        const resolvedCode = Number(
          (manifestJson && (manifestJson.version_code || manifestJson.versionCode)) ||
            (matchedLocal && matchedLocal.versionCode) ||
            0
        );
        const resolvedMinCode = Number(
          (manifestJson &&
            (manifestJson.minimum_supported_version_code ||
              (typeof manifestJson.minimumSupportedVersion === "number"
                ? manifestJson.minimumSupportedVersion
                : 0) ||
              (typeof manifestJson.minimum_supported_version === "number"
                ? manifestJson.minimum_supported_version
                : 0))) ||
            (matchedLocal && matchedLocal.minimumSupportedVersion) ||
            1
        );
        const resolvedMinVersion =
          typeof (manifestJson && manifestJson.minimum_supported_version) === "string"
            ? sanitizeSemverVersionName(manifestJson.minimum_supported_version, "1.0.0")
            : "1.0.0";
        const resolvedForce = Boolean(
          (manifestJson &&
            (manifestJson.force_update || manifestJson.mandatoryUpdate || manifestJson.mandatory)) ||
            (matchedLocal && (matchedLocal.mandatory || matchedLocal.mandatoryUpdate))
        );
        const resolvedDownloadUrl =
          (apkAsset && apkAsset.browser_download_url) ||
          (manifestJson && (manifestJson.download_url || manifestJson.apkDownloadUrl || manifestJson.apkUrl)) ||
          "";
        const resolvedSha256 =
          (manifestJson && (manifestJson.sha256 || manifestJson.apkSha256)) ||
          rawDigest ||
          (matchedLocal && matchedLocal.apkSha256) ||
          "";
        const resolvedNotes =
          (manifestJson && (manifestJson.release_notes || manifestJson.releaseNotes)) ||
          rel.body ||
          "";
        const publishedAt = rel.published_at || (manifestJson && manifestJson.published_at) || "";
        return sendJson(req, res, 200, {
          ok: true,
          source: "backend_github_verified",
          app_name: "AASANI",
          version: resolvedSemver,
          version_code: resolvedCode,
          minimum_supported_version: resolvedMinVersion,
          minimum_supported_version_code: resolvedMinCode,
          force_update: resolvedForce,
          release_notes: resolvedNotes,
          download_url: resolvedDownloadUrl,
          published_at: publishedAt,
          releaseTag: rel.tag_name,
          releaseTitle: rel.name || (manifestJson && manifestJson.releaseTitle) || rel.tag_name,
          versionName: resolvedSemver,
          versionCode: resolvedCode,
          minimumSupportedVersion: resolvedMinCode,
          mandatoryUpdate: resolvedForce,
          importance:
            (manifestJson && manifestJson.importance) ||
            (matchedLocal && matchedLocal.importance) ||
            (resolvedForce ? "mandatory" : "optional"),
          releaseNotes: resolvedNotes,
          releaseDate: String(publishedAt || "").slice(0, 10),
          apkDownloadUrl: resolvedDownloadUrl,
          apkUrl: resolvedDownloadUrl,
          apkSizeBytes: Number(
            (apkAsset && apkAsset.size) || (manifestJson && manifestJson.apkSizeBytes) || 0
          ),
          apkSha256: resolvedSha256,
          sha256: resolvedSha256,
          applicationName: "AASANI",
          packageName: EXPECTED_PACKAGE_ID,
          packageId: EXPECTED_PACKAGE_ID,
          mandatory: resolvedForce,
          signingSha256:
            (manifestJson && manifestJson.signingSha256) ||
            EXPECTED_SIGNING_SHA256 ||
            (matchedLocal && matchedLocal.signingSha256) ||
            "",
        });
      }

      if (latestLocal) {
        return sendJson(req, res, 200, Object.assign({ ok: true, source: "backend_cache" }, latestLocal));
      }
      return sendJson(req, res, 404, {
        ok: false,
        message: "No published AASANI APK release found yet.",
      });
    }

    if (req.method === "POST" && pathname === "/api/updates/telemetry") {
      const buf = await readBodyBuffer(req, 16 * 1024);
      const body = JSON.parse(buf.toString("utf8") || "{}");
      const versionKey = String(body.versionCode || "unknown").replace(/[^0-9A-Za-z._-]/g, "");
      const versionName = String(body.versionName || "").trim().slice(0, 32);
      const t = readTelemetryStore();
      t.totalChecks = (Number(t.totalChecks) || 0) + 1;
      t.versionCounts = t.versionCounts || {};
      t.versionCounts[versionKey] = (Number(t.versionCounts[versionKey]) || 0) + 1;
      t.latestReportedVersion = versionName
        ? `v${versionName} (Build ${versionKey})`
        : versionKey;
      t.lastCheckAt = new Date().toISOString();
      writeTelemetryStore(t);
      return sendJson(req, res, 200, { ok: true });
    }

    if (req.method === "POST" && pathname === "/api/customer/shopping-lists/sync") {
      const buf = await readBodyBuffer(req, MAX_JSON_BODY_BYTES);
      const body = JSON.parse(buf.toString("utf8") || "{}");
      const customerId = String(body.customerId || "").trim();
      const phone = String(body.phone || "").replace(/\D/g, "");
      const authHash = String(body.authHash || "").trim();
      if (!/^ILM-\d+$/.test(customerId) || phone.length < 10 || authHash.length < 16) {
        return sendJson(req, res, 400, {
          ok: false,
          message: "Valid Customer ID, mobile number, and authentication hash are required.",
        });
      }

      const listsStore = readShoppingListsStore();
      const verifierDigest = sha256Hex(`${customerId}:${phone}:${authHash}`);
      const accountKey = customerId;
      const existing = listsStore.accounts[accountKey];

      if (existing) {
        const expectedBuf = Buffer.from(existing.verifierDigest, "utf8");
        const providedBuf = Buffer.from(verifierDigest, "utf8");
        if (
          expectedBuf.length !== providedBuf.length ||
          !crypto.timingSafeEqual(expectedBuf, providedBuf)
        ) {
          return sendJson(req, res, 403, {
            ok: false,
            message: "Account credentials do not match synced shopping list owner.",
          });
        }
      }

      const deletedIds = Array.isArray(body.deletedListIds)
        ? body.deletedListIds.map((d) => String(d || "")).filter(Boolean)
        : [];
      const mergedDeleted = Array.from(
        new Set([...(existing && Array.isArray(existing.deletedListIds) ? existing.deletedListIds : []), ...deletedIds])
      ).slice(-200);
      const mergedLists = mergeCustomerShoppingLists(
        existing ? existing.lists : [],
        body.lists,
        mergedDeleted
      );
      const syncedAt = new Date().toISOString();
      listsStore.accounts[accountKey] = {
        customerId,
        phone,
        verifierDigest: existing ? existing.verifierDigest : verifierDigest,
        deletedListIds: mergedDeleted,
        lists: mergedLists,
        syncedAt,
      };
      writeShoppingListsStore(listsStore);

      return sendJson(req, res, 200, {
        ok: true,
        customerId,
        syncedAt,
        lists: mergedLists,
      });
    }

    if (req.method === "GET" && pathname === "/api/admin/auth/status") {
      const active = getEffectiveAdminCredentialRecord();
      return sendJson(req, res, 200, {
        ok: true,
        configured: true,
        initialized: Boolean(active),
        setupRequired: !active,
        envManaged: Boolean(active && active.envManaged),
        recoveryConfigured: Boolean(ILMORA_ADMIN_SECRET),
        username: FIXED_ADMIN_USERNAME,
        usernameHint: FIXED_ADMIN_USERNAME,
      });
    }

    if (req.method === "POST" && pathname === "/api/admin/auth/setup") {
      const existing = getEffectiveAdminCredentialRecord();
      if (existing) {
        return sendJson(req, res, 409, {
          ok: false,
          message: existing.envManaged
            ? "Admin credentials are managed via server environment variables."
            : "Admin account has already been initialized.",
        });
      }
      const buf = await readBodyBuffer(req, MAX_JSON_BODY_BYTES);
      const body = JSON.parse(buf.toString("utf8") || "{}");
      const rawUser = String(body.username || FIXED_ADMIN_USERNAME).trim().toLowerCase();
      if (rawUser !== FIXED_ADMIN_USERNAME) {
        return sendJson(req, res, 400, {
          ok: false,
          message: "Admin username is fixed to 'admin' and cannot be changed.",
        });
      }
      const pwdCheck = validateAdminPasswordInput(body.password);
      if (!pwdCheck.ok) {
        return sendJson(req, res, 400, { ok: false, message: pwdCheck.message });
      }
      if (body.confirmPassword !== undefined && String(body.confirmPassword) !== pwdCheck.password) {
        return sendJson(req, res, 400, {
          ok: false,
          message: "Password confirmation does not match.",
        });
      }
      const nowIso = new Date().toISOString();
      const record = {
        username: FIXED_ADMIN_USERNAME,
        fullName: "ILMORA Admin",
        passwordHash: hashPasswordScrypt(pwdCheck.password),
        tokenVersion: 1,
        createdAt: nowIso,
        updatedAt: nowIso,
      };
      writeAdminAuthStore(record);
      const session = signAdminSessionToken(FIXED_ADMIN_USERNAME, record.tokenVersion);
      return sendJson(req, res, 201, {
        ok: true,
        username: FIXED_ADMIN_USERNAME,
        fullName: record.fullName,
        role: "admin",
        token: session.token,
        expiresAt: session.expiresAt,
      });
    }

    if (req.method === "POST" && pathname === "/api/admin/auth/login") {
      const clientKey = `login:${String((req.socket && req.socket.remoteAddress) || "local")}`;
      const limit = checkLoginRateLimit(clientKey);
      if (!limit.allowed) {
        return sendJson(req, res, 429, {
          ok: false,
          message: `Too many failed Admin login attempts. Please wait ${limit.retryAfterSeconds}s and try again.`,
        });
      }
      const active = getEffectiveAdminCredentialRecord();
      if (!active) {
        return sendJson(req, res, 409, {
          ok: false,
          setupRequired: true,
          message: "Admin account is not initialized yet. Complete first-run Admin password creation.",
        });
      }
      const buf = await readBodyBuffer(req, MAX_JSON_BODY_BYTES);
      const body = JSON.parse(buf.toString("utf8") || "{}");
      const providedUser = String(body.username || "").trim().toLowerCase();
      const password = String(body.password || "");
      if (
        !password ||
        providedUser !== FIXED_ADMIN_USERNAME ||
        !verifyPasswordScrypt(password, active.passwordHash)
      ) {
        recordFailedLoginAttempt(clientKey);
        return sendJson(req, res, 401, {
          ok: false,
          message: "Invalid Admin username or password.",
        });
      }
      clearLoginAttempts(clientKey);
      const session = signAdminSessionToken(FIXED_ADMIN_USERNAME, active.tokenVersion);
      return sendJson(req, res, 200, {
        ok: true,
        username: FIXED_ADMIN_USERNAME,
        fullName: active.fullName,
        role: "admin",
        token: session.token,
        expiresAt: session.expiresAt,
      });
    }

    if (req.method === "GET" && pathname === "/api/admin/auth/session") {
      const verified = verifyAdminBearerToken(req);
      if (!verified.ok) {
        return sendJson(req, res, verified.status, { ok: false, message: verified.message });
      }
      return sendJson(req, res, 200, {
        ok: true,
        authenticated: true,
        username: FIXED_ADMIN_USERNAME,
        role: verified.payload.role,
        expiresAt: new Date(verified.payload.exp).toISOString(),
      });
    }

    if (req.method === "POST" && pathname === "/api/admin/auth/logout") {
      const verified = verifyAdminBearerToken(req);
      if (verified.ok && verified.payload && verified.payload.jti) {
        revokedAdminSessionIds.add(verified.payload.jti);
        if (revokedAdminSessionIds.size > 500) {
          const oldest = revokedAdminSessionIds.values().next().value;
          revokedAdminSessionIds.delete(oldest);
        }
      }
      return sendJson(req, res, 200, { ok: true });
    }

    if (req.method === "POST" && pathname === "/api/admin/auth/change-password") {
      const verified = verifyAdminBearerToken(req);
      if (!verified.ok) {
        return sendJson(req, res, verified.status, { ok: false, message: verified.message });
      }
      const active = getEffectiveAdminCredentialRecord();
      if (!active || active.envManaged) {
        return sendJson(req, res, 409, {
          ok: false,
          message: "Environment-managed Admin password must be updated via ILMORA_ADMIN_PASSWORD_HASH.",
        });
      }
      const buf = await readBodyBuffer(req, MAX_JSON_BODY_BYTES);
      const body = JSON.parse(buf.toString("utf8") || "{}");
      const currentPassword = String(body.currentPassword || "");
      if (!verifyPasswordScrypt(currentPassword, active.passwordHash)) {
        return sendJson(req, res, 403, { ok: false, message: "Current password is incorrect." });
      }
      const pwdCheck = validateAdminPasswordInput(body.newPassword);
      if (!pwdCheck.ok) {
        return sendJson(req, res, 400, { ok: false, message: pwdCheck.message });
      }
      if (body.confirmPassword !== undefined && String(body.confirmPassword) !== pwdCheck.password) {
        return sendJson(req, res, 400, {
          ok: false,
          message: "New password confirmation does not match.",
        });
      }
      if (pwdCheck.password === currentPassword) {
        return sendJson(req, res, 400, {
          ok: false,
          message: "New password must be different from your current password.",
        });
      }
      const existingStore = readAdminAuthStore() || {};
      const nextTokenVersion = Math.max(1, Number(existingStore.tokenVersion) || 1) + 1;
      writeAdminAuthStore({
        username: FIXED_ADMIN_USERNAME,
        fullName: existingStore.fullName || "ILMORA Admin",
        passwordHash: hashPasswordScrypt(pwdCheck.password),
        tokenVersion: nextTokenVersion,
        createdAt: existingStore.createdAt || new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      });
      const nextSession = signAdminSessionToken(FIXED_ADMIN_USERNAME, nextTokenVersion);
      return sendJson(req, res, 200, {
        ok: true,
        message: "Admin password updated securely. Previous password is now invalid.",
        token: nextSession.token,
        expiresAt: nextSession.expiresAt,
      });
    }

    if (req.method === "POST" && pathname === "/api/admin/auth/recover") {
      const clientKey = `recover:${String((req.socket && req.socket.remoteAddress) || "local")}`;
      const limit = checkLoginRateLimit(clientKey);
      if (!limit.allowed) {
        return sendJson(req, res, 429, {
          ok: false,
          message: `Too many recovery attempts. Please wait ${limit.retryAfterSeconds}s and try again.`,
        });
      }
      const auth = verifyAdminHeader(req);
      if (!auth.ok) {
        if (auth.status === 401 || auth.status === 403) {
          recordFailedLoginAttempt(clientKey);
        }
        return sendJson(req, res, auth.status, { ok: false, message: auth.message });
      }
      clearLoginAttempts(clientKey);
      const active = getEffectiveAdminCredentialRecord();
      if (active && active.envManaged) {
        return sendJson(req, res, 409, {
          ok: false,
          message: "Environment-managed Admin password must be updated via ILMORA_ADMIN_PASSWORD_HASH.",
        });
      }
      const buf = await readBodyBuffer(req, MAX_JSON_BODY_BYTES);
      const body = JSON.parse(buf.toString("utf8") || "{}");
      const pwdCheck = validateAdminPasswordInput(body.newPassword);
      if (!pwdCheck.ok) {
        return sendJson(req, res, 400, { ok: false, message: pwdCheck.message });
      }
      if (body.confirmPassword !== undefined && String(body.confirmPassword) !== pwdCheck.password) {
        return sendJson(req, res, 400, {
          ok: false,
          message: "New password confirmation does not match.",
        });
      }
      const existingStore = readAdminAuthStore() || {};
      const nextTokenVersion = Math.max(1, Number(existingStore.tokenVersion) || 1) + 1;
      const nowIso = new Date().toISOString();
      writeAdminAuthStore({
        username: FIXED_ADMIN_USERNAME,
        fullName: existingStore.fullName || "ILMORA Admin",
        passwordHash: hashPasswordScrypt(pwdCheck.password),
        tokenVersion: nextTokenVersion,
        createdAt: existingStore.createdAt || nowIso,
        updatedAt: nowIso,
        recoveredAt: nowIso,
      });
      clearLoginAttempts(`login:${String((req.socket && req.socket.remoteAddress) || "local")}`);
      return sendJson(req, res, 200, {
        ok: true,
        username: FIXED_ADMIN_USERNAME,
        message: "Admin password reset securely. Sign in with your new password.",
      });
    }

    // All /api/github/* routes require verified Admin secret
    if (pathname.startsWith("/api/github/")) {
      const auth = verifyAdminHeader(req);
      if (!auth.ok) {
        return sendJson(req, res, auth.status, { ok: false, message: auth.message });
      }

      if (req.method === "GET" && pathname === "/api/github/status") {
        const repoRes = await githubFetch(
          `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}`
        );
        const store = readReleasesStore();
        const telemetry = readTelemetryStore();
        return sendJson(req, res, repoRes.ok ? 200 : repoRes.status, {
          ok: repoRes.ok,
          repository: `${GITHUB_OWNER}/${GITHUB_REPO}`,
          tokenConfigured: Boolean(GITHUB_TOKEN),
          writeOperationsReady: Boolean(GITHUB_TOKEN && ILMORA_ADMIN_SECRET),
          repoInfo: repoRes.json
            ? {
                fullName: repoRes.json.full_name,
                htmlUrl: repoRes.json.html_url,
                visibility: repoRes.json.visibility || (repoRes.json.private ? "private" : "public"),
                defaultBranch: repoRes.json.default_branch,
                pushedAt: repoRes.json.pushed_at,
                openIssues: repoRes.json.open_issues_count,
              }
            : null,
          publishedReleases: store.releases,
          telemetry: Object.assign({}, telemetry, {
            updateChecksTotal: Number(telemetry.totalChecks) || 0,
            latestReportedVersion: telemetry.latestReportedVersion || "—",
          }),
        });
      }

      if (req.method === "POST" && pathname === "/api/github/files/commit") {
        if (!GITHUB_TOKEN) {
          return sendJson(req, res, 503, {
            ok: false,
            message: "GITHUB_TOKEN is not configured on the backend server. Read-only mode active.",
          });
        }
        const buf = await readBodyBuffer(req, MAX_JSON_BODY_BYTES);
        const body = JSON.parse(buf.toString("utf8") || "{}");
        const repoPath = normalizeRepoPath(body.path);
        if (isProtectedRepoPath(repoPath)) {
          return sendJson(req, res, 403, {
            ok: false,
            message: `Protected critical file cannot be modified remotely: ${repoPath}`,
          });
        }
        const commitMessage = String(body.message || "").trim();
        if (commitMessage.length < 4) {
          return sendJson(req, res, 400, {
            ok: false,
            message: "A descriptive commit message (min 4 characters) is required.",
          });
        }
        const branch = String(body.branch || GITHUB_DEFAULT_BRANCH).trim();
        if (!/^[A-Za-z0-9._/-]+$/.test(branch)) {
          return sendJson(req, res, 400, { ok: false, message: "Invalid branch name." });
        }

        const contentBase64 = body.contentBase64
          ? String(body.contentBase64)
          : Buffer.from(String(body.contentText || ""), "utf8").toString("base64");

        const encodedPath = repoPath.split("/").map(encodeURIComponent).join("/");
        let existingSha = body.sha ? String(body.sha).trim() : "";
        if (!existingSha) {
          const checkRes = await githubFetch(
            `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/contents/${encodedPath}?ref=${encodeURIComponent(branch)}`
          );
          if (checkRes.ok && checkRes.json && checkRes.json.sha) {
            existingSha = checkRes.json.sha;
          }
        }

        const putBody = {
          message: `${commitMessage} [Admin: ${String(body.adminId || "ADMIN").slice(0, 40)}]`,
          content: contentBase64,
          branch,
        };
        if (existingSha) putBody.sha = existingSha;

        const putRes = await githubFetch(
          `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/contents/${encodedPath}`,
          {
            method: "PUT",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(putBody),
          }
        );

        if (!putRes.ok || !putRes.json) {
          return sendJson(req, res, putRes.status || 502, {
            ok: false,
            message:
              (putRes.json && putRes.json.message) ||
              `GitHub commit rejected (HTTP ${putRes.status}).`,
          });
        }

        return sendJson(req, res, 200, {
          ok: true,
          path: repoPath,
          branch,
          commitSha: putRes.json.commit && putRes.json.commit.sha,
          commitUrl: putRes.json.commit && putRes.json.commit.html_url,
          contentSha: putRes.json.content && putRes.json.content.sha,
        });
      }

      if (req.method === "POST" && pathname === "/api/github/releases/upload-and-publish") {
        if (!GITHUB_TOKEN) {
          return sendJson(req, res, 503, {
            ok: false,
            message: "GITHUB_TOKEN is not configured on the backend server. Cannot publish release.",
          });
        }

        const versionName = String(req.headers["x-ilmora-version-name"] || "").trim();
        const versionCode = Number(req.headers["x-ilmora-version-code"] || 0);
        const releaseTag =
          String(req.headers["x-ilmora-release-tag"] || "").trim() || `v${versionName}`;
        const releaseTitle =
          String(req.headers["x-ilmora-release-title"] || "").trim() || `AASANI ${releaseTag}`;
        const releaseNotes = Buffer.from(
          String(req.headers["x-ilmora-release-notes"] || ""),
          "base64"
        ).toString("utf8");
        const importance = String(req.headers["x-ilmora-importance"] || "optional").trim();
        const mandatoryUpdate =
          String(req.headers["x-ilmora-mandatory"] || "false").trim() === "true";
        const minSupportedVersion = Number(req.headers["x-ilmora-min-version"] || 1);
        const expectedApkSha256 = String(req.headers["x-ilmora-expected-sha256"] || "").trim();
        const packageId = String(req.headers["x-ilmora-package-id"] || "").trim();
        const signingSha256 = String(req.headers["x-ilmora-signing-sha256"] || "")
          .trim()
          .toUpperCase();
        const apkFileName = (
          String(req.headers["x-ilmora-apk-filename"] || "").trim() ||
          `AASANI_v${versionName}.apk`
        ).replace(/[^A-Za-z0-9._-]/g, "_");

        if (!versionName) {
          return sendJson(req, res, 400, { ok: false, message: "versionName is required." });
        }
        if (packageId !== EXPECTED_PACKAGE_ID) {
          return sendJson(req, res, 400, {
            ok: false,
            message: `Package ID mismatch (${packageId}). Expected ${EXPECTED_PACKAGE_ID}.`,
          });
        }
        if (EXPECTED_SIGNING_SHA256 && signingSha256 !== EXPECTED_SIGNING_SHA256) {
          return sendJson(req, res, 400, {
            ok: false,
            message: "Signing certificate SHA-256 does not match production keystore.",
          });
        }

        const relStore = readReleasesStore();
        const maxPublishedCode = relStore.releases.reduce(
          (mx, r) => Math.max(mx, Number(r.versionCode) || 0),
          0
        );
        if (versionCode <= maxPublishedCode) {
          return sendJson(req, res, 400, {
            ok: false,
            message: `versionCode (${versionCode}) must be higher than latest published versionCode (${maxPublishedCode}).`,
          });
        }

        const apkBuffer = await readBodyBuffer(req, MAX_APK_UPLOAD_BYTES);
        const verifiedSha256 = verifyApkBufferBasics(apkBuffer, expectedApkSha256, versionCode);
        const releaseDate = new Date().toISOString().slice(0, 10);

        const structuredBody = [
          releaseNotes.trim(),
          "",
          "---",
          `versionName: ${versionName}`,
          `versionCode: ${versionCode}`,
          `minimumSupportedVersion: ${minSupportedVersion}`,
          `mandatoryUpdate: ${mandatoryUpdate}`,
          `importance: ${importance}`,
          `apkSha256: ${verifiedSha256}`,
          `packageId: ${packageId}`,
          signingSha256 ? `signingSha256: ${signingSha256}` : "",
        ]
          .filter((line, idx, arr) => line !== "" || (idx > 0 && arr[idx - 1] !== ""))
          .join("\n");

        // 1. Create Draft GitHub Release
        const createRel = await githubFetch(
          `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              tag_name: releaseTag,
              target_commitish: GITHUB_DEFAULT_BRANCH,
              name: releaseTitle,
              body: structuredBody,
              draft: true,
              prerelease: false,
            }),
          }
        );

        if (!createRel.ok || !createRel.json || !createRel.json.id) {
          return sendJson(req, res, createRel.status || 502, {
            ok: false,
            message:
              (createRel.json && createRel.json.message) ||
              `Failed to create GitHub Release draft (HTTP ${createRel.status}).`,
          });
        }

        const releaseId = createRel.json.id;
        const uploadBase = String(createRel.json.upload_url || "").replace(/\{.*$/, "");

        // 2. Upload APK asset
        const upApk = await githubFetch(
          `${uploadBase}?name=${encodeURIComponent(apkFileName)}`,
          {
            method: "POST",
            headers: {
              "Content-Type": "application/vnd.android.package-archive",
              "Content-Length": String(apkBuffer.length),
            },
            body: apkBuffer,
          }
        );

        if (!upApk.ok || !upApk.json || !upApk.json.browser_download_url) {
          return sendJson(req, res, upApk.status || 502, {
            ok: false,
            message:
              (upApk.json && upApk.json.message) || "Failed to upload APK asset to GitHub.",
          });
        }

        const apkDownloadUrl = upApk.json.browser_download_url;

        // 3. Upload companion version.json asset with verified SHA-256
        const manifestPayload = {
          applicationName: "AASANI",
          appName: "AASANI",
          packageName: EXPECTED_PACKAGE_ID,
          packageId: EXPECTED_PACKAGE_ID,
          signingSha256,
          versionName,
          versionCode,
          releaseTag,
          releaseTitle,
          releaseNotes,
          releaseDate,
          apkUrl: apkDownloadUrl,
          apkDownloadUrl,
          apkSizeBytes: apkBuffer.length,
          sha256: verifiedSha256,
          apkSha256: verifiedSha256,
          minimumSupportedVersion: minSupportedVersion,
          mandatory: mandatoryUpdate,
          mandatoryUpdate,
          importance,
        };
        const manifestBuf = Buffer.from(JSON.stringify(manifestPayload, null, 2), "utf8");
        const upManifest = await githubFetch(`${uploadBase}?name=version.json`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "Content-Length": String(manifestBuf.length),
          },
          body: manifestBuf,
        });

        // 4. Publish Release (draft: false)
        const publishRel = await githubFetch(
          `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/releases/${releaseId}`,
          {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ draft: false }),
          }
        );

        if (!publishRel.ok || !publishRel.json) {
          return sendJson(req, res, publishRel.status || 502, {
            ok: false,
            message: "APK uploaded but failed to publish release on GitHub.",
          });
        }

        // 5. Verify published asset URL is live
        const verifyHead = await fetch(apkDownloadUrl, {
          method: "HEAD",
          redirect: "manual",
          headers: { "User-Agent": `ILMORA-Secure-Backend/${ILMORA_VERSION_NAME}` },
        });
        if (!(verifyHead.status >= 200 && verifyHead.status < 400)) {
          return sendJson(req, res, 502, {
            ok: false,
            message: `Published release asset returned unexpected status ${verifyHead.status}.`,
          });
        }

        const publishedIso = publishRel.json.published_at || new Date().toISOString();
        const rootVersionManifest = {
          app_name: "AASANI",
          version: versionName,
          version_code: versionCode,
          minimum_supported_version: "1.0.0",
          minimum_supported_version_code: minSupportedVersion,
          force_update: mandatoryUpdate,
          release_notes: releaseNotes.trim() || releaseTitle,
          download_url: apkDownloadUrl,
          sha256: verifiedSha256,
          published_at: publishedIso,
        };
        try {
          const checkRootMf = await githubFetch(
            `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/contents/version-manifest.json?ref=${encodeURIComponent(GITHUB_DEFAULT_BRANCH)}`
          );
          const putRootBody = {
            message: `chore(release): sync version-manifest.json for AASANI v${versionName} (Build ${versionCode}) [skip ci]`,
            content: Buffer.from(JSON.stringify(rootVersionManifest, null, 2) + "\n", "utf8").toString("base64"),
            branch: GITHUB_DEFAULT_BRANCH,
          };
          if (checkRootMf.ok && checkRootMf.json && checkRootMf.json.sha) {
            putRootBody.sha = checkRootMf.json.sha;
          }
          await githubFetch(
            `https://api.github.com/repos/${GITHUB_OWNER}/${GITHUB_REPO}/contents/version-manifest.json`,
            {
              method: "PUT",
              headers: { "Content-Type": "application/json" },
              body: JSON.stringify(putRootBody),
            }
          );
        } catch {
          // Non-blocking if token lacks branch Contents write access
        }

        const savedRecord = Object.assign({}, manifestPayload, rootVersionManifest, {
          releaseId,
          releaseUrl: publishRel.json.html_url,
          versionJsonUrl: upManifest.json ? upManifest.json.browser_download_url : "",
          publishedAt: publishedIso,
          assetVerified: true,
        });

        relStore.releases.unshift(savedRecord);
        writeReleasesStore(relStore);

        return sendJson(req, res, 200, {
          ok: true,
          release: savedRecord,
        });
      }
    }

    return sendJson(req, res, 404, { ok: false, message: "Endpoint not found." });
  } catch (err) {
    return sendJson(req, res, 400, {
      ok: false,
      message: err && err.message ? err.message : "Request failed.",
    });
  }
}

if (require.main === module) {
  ensureDataFiles();
  const server = http.createServer(handleRequest);
  server.listen(PORT, () => {
    console.log(`ILMORA Secure Backend listening on port ${PORT} for ${GITHUB_OWNER}/${GITHUB_REPO}`);
  });
}

module.exports = {
  handleRequest,
  validateGitHubSegment,
  normalizeRepoPath,
  isProtectedRepoPath,
  verifyApkBufferBasics,
  sha256Hex,
  sanitizeSemverVersionName,
  hashPasswordScrypt,
  verifyPasswordScrypt,
};

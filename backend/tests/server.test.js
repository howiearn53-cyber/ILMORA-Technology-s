"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { EventEmitter } = require("node:events");
const {
  handleRequest,
  validateGitHubSegment,
  normalizeRepoPath,
  isProtectedRepoPath,
  verifyApkBufferBasics,
  sha256Hex,
  sanitizeSemverVersionName,
} = require("../server");

function invokeHandler(method, url, bodyObj = null, headers = {}) {
  return new Promise((resolve) => {
    const req = new EventEmitter();
    req.method = method;
    req.url = url;
    req.headers = Object.assign({ host: "localhost" }, headers);
    let status = 200;
    let raw = "";
    const res = {
      setHeader() {},
      writeHead(code) { status = code; },
      end(chunk) {
        if (chunk) raw += String(chunk);
        resolve({ status, json: raw ? JSON.parse(raw) : null });
      },
    };
    handleRequest(req, res);
    process.nextTick(() => {
      if (bodyObj != null) {
        req.emit("data", Buffer.from(JSON.stringify(bodyObj), "utf8"));
      }
      req.emit("end");
    });
  });
}

test("validates repository segments and blocks traversal", () => {
  assert.equal(validateGitHubSegment("howiearn53-cyber"), "howiearn53-cyber");
  assert.equal(validateGitHubSegment("ILMORA-Technology-s"), "ILMORA-Technology-s");
  assert.throws(() => validateGitHubSegment("../other"));
  assert.equal(normalizeRepoPath("docs/changelog.md"), "docs/changelog.md");
  assert.throws(() => normalizeRepoPath("../../etc/passwd"));
});

test("sanitizes semver versionName and rejects brand strings like vAASANI", () => {
  assert.equal(sanitizeSemverVersionName("v1.9.0", "1.9.0"), "1.9.0");
  assert.equal(sanitizeSemverVersionName("AASANI v1.9.0 (Build 10)", "1.9.0"), "1.9.0");
  assert.equal(sanitizeSemverVersionName("AASANI_v1.9.0.apk", "1.0.0"), "1.9.0");
  assert.equal(sanitizeSemverVersionName("AASANI_v2.0.1.apk", "1.0.0"), "2.0.1");
  assert.equal(sanitizeSemverVersionName("AASANI", "1.9.0"), "1.9.0");
  assert.equal(sanitizeSemverVersionName("vAASANI", "1.9.0"), "1.9.0");
});

test("blocks critical keystore and signing paths from remote write", () => {
  assert.equal(isProtectedRepoPath("debug.keystore"), true);
  assert.equal(isProtectedRepoPath("app/my-upload-key.jks"), true);
  assert.equal(isProtectedRepoPath(".env"), true);
  assert.equal(isProtectedRepoPath(".git/config"), true);
  assert.equal(isProtectedRepoPath("docs/release-notes.md"), false);
});

test("verifies APK ZIP header and SHA-256 digest strictly", () => {
  const buf = Buffer.alloc(120 * 1024, 0x41);
  buf[0] = 0x50;
  buf[1] = 0x4b;
  buf[2] = 0x03;
  buf[3] = 0x04;
  const digest = sha256Hex(buf);
  assert.equal(verifyApkBufferBasics(buf, digest, 4), digest);
  assert.throws(() => verifyApkBufferBasics(buf, "0".repeat(64), 4), /SHA-256 mismatch/);
  assert.throws(() => verifyApkBufferBasics(Buffer.from("not-apk"), digest, 4));
});

test("serves /health v1.9.0 and rejects unauthorized /api/github calls without secret", async () => {
  const health = await invokeHandler("GET", "/health");
  assert.equal(health.status, 200);
  assert.equal(health.json.ok, true);
  assert.equal(health.json.version, "1.9.0");
  assert.equal(health.json.versionCode, 10);
  assert.equal(health.json.repository, "howiearn53-cyber/ILMORA-Technology-s");

  const unauth = await invokeHandler("GET", "/api/github/status");
  assert.equal(unauth.json.ok, false);
  assert.ok([401, 503].includes(unauth.status));
});

test("records telemetry pings cleanly", async () => {
  const res = await invokeHandler("POST", "/api/updates/telemetry", {
    versionCode: 10,
    versionName: "1.9.0",
  });
  assert.equal(res.status, 200);
  assert.equal(res.json.ok, true);
});

test("syncs customer shopping lists across devices and enforces account authHash match", async () => {
  const fs = require("node:fs");
  const path = require("node:path");
  const listsFile = path.join(__dirname, "..", "data", "shopping_lists.json");
  const prevRaw = fs.existsSync(listsFile) ? fs.readFileSync(listsFile, "utf8") : null;
  try {
    const custId = "ILM-99901";
    const validHash = "salt:abcdef0123456789abcdef0123456789";
    const firstSync = await invokeHandler("POST", "/api/customer/shopping-lists/sync", {
      customerId: custId,
      phone: "03001234567",
      authHash: validHash,
      lists: [
        {
          id: "LST-TEST-1",
          name: "Weekly Kitchen",
          updatedAt: "2026-12-06T08:00:00Z",
          items: [
            { id: "LITEM-1", productId: "P-1", customName: "", qty: 2, checked: false, status: "pending" },
          ],
        },
      ],
      deletedListIds: [],
    });
    assert.equal(firstSync.status, 200);
    assert.equal(firstSync.json.ok, true);
    assert.equal(firstSync.json.lists.length, 1);
    assert.equal(firstSync.json.lists[0].items[0].status, "pending");

    const wrongHashSync = await invokeHandler("POST", "/api/customer/shopping-lists/sync", {
      customerId: custId,
      phone: "03001234567",
      authHash: "wrong:000000000000000000000000000000",
      lists: [],
      deletedListIds: [],
    });
    assert.equal(wrongHashSync.status, 403);
    assert.equal(wrongHashSync.json.ok, false);
  } finally {
    if (prevRaw !== null) {
      fs.writeFileSync(listsFile, prevRaw, "utf8");
    }
  }
});

test("supports fixed 'admin' setup, Bearer login, password change, old password invalidation, and logout revocation", async () => {
  const fs = require("node:fs");
  const path = require("node:path");
  const authFile = path.join(__dirname, "..", "data", "admin_auth.json");
  const prevRaw = fs.existsSync(authFile) ? fs.readFileSync(authFile, "utf8") : null;
  if (fs.existsSync(authFile)) fs.unlinkSync(authFile);
  try {
    const statusBefore = await invokeHandler("GET", "/api/admin/auth/status");
    assert.equal(statusBefore.status, 200);
    assert.equal(statusBefore.json.setupRequired, true);
    assert.equal(statusBefore.json.username, "admin");

    const rejectCustomUser = await invokeHandler("POST", "/api/admin/auth/setup", {
      username: "custom_user",
      password: "admin123",
    });
    assert.equal(rejectCustomUser.status, 400);

    const setupRes = await invokeHandler("POST", "/api/admin/auth/setup", {
      username: "admin",
      password: "admin123",
      confirmPassword: "admin123",
    });
    assert.equal(setupRes.status, 201);
    assert.equal(setupRes.json.ok, true);
    assert.equal(setupRes.json.username, "admin");
    assert.ok(setupRes.json.token);

    const secondSetup = await invokeHandler("POST", "/api/admin/auth/setup", {
      username: "admin",
      password: "admin128",
    });
    assert.equal(secondSetup.status, 409);

    const badLogin = await invokeHandler("POST", "/api/admin/auth/login", {
      username: "admin",
      password: "WrongPassword!9",
    });
    assert.equal(badLogin.status, 401);

    const goodLogin = await invokeHandler("POST", "/api/admin/auth/login", {
      username: "admin",
      password: "admin123",
    });
    assert.equal(goodLogin.status, 200);
    assert.equal(goodLogin.json.ok, true);
    assert.equal(goodLogin.json.username, "admin");
    const token = goodLogin.json.token;

    const sessionOk = await invokeHandler("GET", "/api/admin/auth/session", null, {
      authorization: `Bearer ${token}`,
    });
    assert.equal(sessionOk.status, 200);
    assert.equal(sessionOk.json.authenticated, true);
    assert.equal(sessionOk.json.username, "admin");

    const changeRes = await invokeHandler(
      "POST",
      "/api/admin/auth/change-password",
      {
        currentPassword: "admin123",
        newPassword: "admin128",
        confirmPassword: "admin128",
      },
      { authorization: `Bearer ${token}` }
    );
    assert.equal(changeRes.status, 200);
    assert.equal(changeRes.json.ok, true);
    assert.ok(changeRes.json.token);

    // Previous password must immediately become invalid
    const oldPasswordLogin = await invokeHandler("POST", "/api/admin/auth/login", {
      username: "admin",
      password: "admin123",
    });
    assert.equal(oldPasswordLogin.status, 401);

    const rotatedLogin = await invokeHandler("POST", "/api/admin/auth/login", {
      username: "admin",
      password: "admin128",
    });
    assert.equal(rotatedLogin.status, 200);
    assert.equal(rotatedLogin.json.ok, true);

    const logoutRes = await invokeHandler("POST", "/api/admin/auth/logout", {}, {
      authorization: `Bearer ${rotatedLogin.json.token}`,
    });
    assert.equal(logoutRes.status, 200);

    const sessionAfterLogout = await invokeHandler("GET", "/api/admin/auth/session", null, {
      authorization: `Bearer ${rotatedLogin.json.token}`,
    });
    assert.equal(sessionAfterLogout.status, 401);
  } finally {
    if (prevRaw !== null) {
      fs.writeFileSync(authFile, prevRaw, "utf8");
    } else if (fs.existsSync(authFile)) {
      fs.unlinkSync(authFile);
    }
  }
});

test("migrates legacy admin_auth.json username to 'admin' without resetting password and enforces authorized recovery", async () => {
  const fs = require("node:fs");
  const path = require("node:path");
  const authFile = path.join(__dirname, "..", "data", "admin_auth.json");
  const prevRaw = fs.existsSync(authFile) ? fs.readFileSync(authFile, "utf8") : null;
  const prevSecret = process.env.ILMORA_ADMIN_SECRET;
  const serverPath = require.resolve("../server");
  try {
    process.env.ILMORA_ADMIN_SECRET = "TestRecoverySecret!99";
    delete require.cache[serverPath];
    const freshServer = require("../server");

    fs.writeFileSync(
      authFile,
      JSON.stringify(
        {
          username: "ilmora_admin",
          fullName: "ILMORA Admin",
          passwordHash: freshServer.hashPasswordScrypt("LegacyAdmin!7"),
          createdAt: "2026-12-01T00:00:00Z",
          updatedAt: "2026-12-01T00:00:00Z",
        },
        null,
        2
      )
    );

    const invokeFresh = (method, url, bodyObj = null, headers = {}) =>
      new Promise((resolve) => {
        const req = new EventEmitter();
        req.method = method;
        req.url = url;
        req.headers = Object.assign({ host: "localhost" }, headers);
        let status = 200;
        let raw = "";
        const res = {
          setHeader() {},
          writeHead(code) { status = code; },
          end(chunk) {
            if (chunk) raw += String(chunk);
            resolve({ status, json: raw ? JSON.parse(raw) : null });
          },
        };
        freshServer.handleRequest(req, res);
        process.nextTick(() => {
          if (bodyObj != null) req.emit("data", Buffer.from(JSON.stringify(bodyObj), "utf8"));
          req.emit("end");
        });
      });

    // Legacy password remains valid under fixed "admin" username without resetting
    const migratedLogin = await invokeFresh("POST", "/api/admin/auth/login", {
      username: "admin",
      password: "LegacyAdmin!7",
    });
    assert.equal(migratedLogin.status, 200);
    assert.equal(migratedLogin.json.username, "admin");

    // Unauthenticated public recovery must be rejected
    const unauthRecover = await invokeFresh("POST", "/api/admin/auth/recover", {
      newPassword: "Recovered!88",
      confirmPassword: "Recovered!88",
    });
    assert.equal(unauthRecover.status, 401);

    // Wrong secret must be rejected
    const badSecretRecover = await invokeFresh(
      "POST",
      "/api/admin/auth/recover",
      { newPassword: "Recovered!88", confirmPassword: "Recovered!88" },
      { "x-ilmora-admin-secret": "WrongSecret" }
    );
    assert.equal(badSecretRecover.status, 403);

    // Authorized recovery resets password securely without revealing old password
    const okRecover = await invokeFresh(
      "POST",
      "/api/admin/auth/recover",
      { newPassword: "Recovered!88", confirmPassword: "Recovered!88" },
      { "x-ilmora-admin-secret": "TestRecoverySecret!99" }
    );
    assert.equal(okRecover.status, 200);
    assert.equal(okRecover.json.ok, true);
    assert.equal(okRecover.json.username, "admin");

    const postRecoverLogin = await invokeFresh("POST", "/api/admin/auth/login", {
      username: "admin",
      password: "Recovered!88",
    });
    assert.equal(postRecoverLogin.status, 200);
  } finally {
    if (prevSecret === undefined) delete process.env.ILMORA_ADMIN_SECRET;
    else process.env.ILMORA_ADMIN_SECRET = prevSecret;
    delete require.cache[serverPath];
    if (prevRaw !== null) {
      fs.writeFileSync(authFile, prevRaw, "utf8");
    } else if (fs.existsSync(authFile)) {
      fs.unlinkSync(authFile);
    }
  }
});

test("serves /api/updates/latest from Cloudflare R2 UPDATE_MANIFEST_URL when configured", async () => {
  const prevManifestUrl = process.env.UPDATE_MANIFEST_URL;
  const prevFetch = global.fetch;
  const serverPath = require.resolve("../server");
  const fakeSha = "a".repeat(64);
  try {
    process.env.UPDATE_MANIFEST_URL = "https://updates.ilmora.pk/aasani/manifest.json";
    global.fetch = async (url) => {
      assert.equal(url, "https://updates.ilmora.pk/aasani/manifest.json");
      return {
        ok: true,
        status: 200,
        async json() {
          return {
            app_name: "AASANI",
            version: "2.0.0",
            version_code: 11,
            minimum_supported_version: "1.9.0",
            minimum_supported_version_code: 10,
            force_update: false,
            release_notes: "Cloudflare R2 CDN rollout",
            download_url: "https://updates.ilmora.pk/releases/2.0.0/AASANI.apk",
            sha256: fakeSha,
            apkSizeBytes: 22800000,
            published_at: "2026-12-11T00:00:00Z",
          };
        },
      };
    };

    delete require.cache[serverPath];
    const freshServer = require("../server");
    const invokeFresh = (method, url) =>
      new Promise((resolve) => {
        const req = new EventEmitter();
        req.method = method;
        req.url = url;
        req.headers = { host: "localhost" };
        let status = 200;
        let raw = "";
        const res = {
          setHeader() {},
          writeHead(code) { status = code; },
          end(chunk) {
            if (chunk) raw += String(chunk);
            resolve({ status, json: raw ? JSON.parse(raw) : null });
          },
        };
        freshServer.handleRequest(req, res);
        process.nextTick(() => req.emit("end"));
      });

    const health = await invokeFresh("GET", "/health");
    assert.equal(health.status, 200);
    assert.equal(health.json.updateManifestConfigured, true);

    const latest = await invokeFresh("GET", "/api/updates/latest");
    assert.equal(latest.status, 200);
    assert.equal(latest.json.ok, true);
    assert.equal(latest.json.source, "cloudflare_r2_manifest");
    assert.equal(latest.json.version, "2.0.0");
    assert.equal(latest.json.version_code, 11);
    assert.equal(latest.json.download_url, "https://updates.ilmora.pk/releases/2.0.0/AASANI.apk");
    assert.equal(latest.json.sha256, fakeSha);
  } finally {
    global.fetch = prevFetch;
    if (prevManifestUrl === undefined) delete process.env.UPDATE_MANIFEST_URL;
    else process.env.UPDATE_MANIFEST_URL = prevManifestUrl;
    delete require.cache[serverPath];
  }
});


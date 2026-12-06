import test from "node:test";
import assert from "node:assert/strict";
import { createHmac, generateKeyPairSync, webcrypto } from "node:crypto";
import { sendFcmWake } from "../src/fcm.ts";

test("FCM sender refuses missing service credentials without network requests", async () => {
  await assert.rejects(
    sendFcmWake({ FIREBASE_PROJECT_ID: "android-serviteur-mcp", DEVICE_TOKEN: "x".repeat(64) }, "a".repeat(100)),
    /service-account credential not configured/
  );
});

test("FCM wake uses short-lived Google OAuth and signed wake_v1 data", async () => {
  const originalFetch = globalThis.fetch;
  const originalCrypto = globalThis.crypto;
  globalThis.crypto = webcrypto;
  const { privateKey } = generateKeyPairSync("rsa", {
    modulusLength: 2048,
    privateKeyEncoding: { type: "pkcs8", format: "pem" },
    publicKeyEncoding: { type: "spki", format: "pem" }
  });
  const env = {
    FIREBASE_PROJECT_ID: "android-serviteur-mcp",
    DEVICE_TOKEN: "a".repeat(64),
    FCM_SERVICE_ACCOUNT_JSON: JSON.stringify({
      type: "service_account",
      project_id: "android-serviteur-mcp",
      client_email: "serviteur-fcm@android-serviteur-mcp.iam.gserviceaccount.com",
      private_key: privateKey
    })
  };
  const seen = [];
  globalThis.fetch = async (url, options) => {
    seen.push(String(url));
    if (String(url) === "https://oauth2.googleapis.com/token") {
      const body = new URLSearchParams(options.body);
      assert.equal(body.get("grant_type"), "urn:ietf:params:oauth:grant-type:jwt-bearer");
      const assertion = body.get("assertion").split(".");
      const claims = JSON.parse(Buffer.from(assertion[1], "base64url"));
      assert.equal(claims.scope, "https://www.googleapis.com/auth/firebase.messaging");
      assert.equal(claims.iss, "serviteur-fcm@android-serviteur-mcp.iam.gserviceaccount.com");
      return new Response(JSON.stringify({ access_token: "short-lived-test-token", expires_in: 3600 }), { status: 200 });
    }
    assert.equal(String(url), "https://fcm.googleapis.com/v1/projects/android-serviteur-mcp/messages:send");
    assert.equal(options.headers.Authorization, "Bearer short-lived-test-token");
    const payload = JSON.parse(options.body);
    assert.equal(payload.message.token, "b".repeat(110));
    assert.equal(payload.message.android.priority, "HIGH");
    assert.equal(payload.message.android.ttl, "120s");
    const data = payload.message.data;
    assert.equal(data.command, "wake_v1");
    assert.match(data.nonce, /^[a-f0-9]{32}$/);
    assert.equal(data.signature, createHmac("sha256", env.DEVICE_TOKEN).update(
      "wake_v1:" + data.timestamp + ":" + data.nonce
    ).digest("hex"));
    assert.ok(Math.abs(Date.now() - Number(data.timestamp)) < 5000);
    return new Response(JSON.stringify({ name: "projects/test/messages/test" }), { status: 200 });
  };
  try {
    assert.deepEqual(await sendFcmWake(env, "b".repeat(110)), { acceptedByFcm: true });
    assert.equal(seen.length, 2);
  } finally {
    globalThis.fetch = originalFetch;
    globalThis.crypto = originalCrypto;
  }
});

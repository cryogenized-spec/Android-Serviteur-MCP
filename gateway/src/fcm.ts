/**
 * Minimal Firebase HTTP v1 sender for an explicitly registered Android Serviteur.
 * The service-account JSON is provided exclusively through a Cloudflare secret.
 * No registration token, OAuth token or private key is returned to MCP clients.
 */
export interface FcmSenderEnv {
  FIREBASE_PROJECT_ID?: string;
  FCM_SERVICE_ACCOUNT_JSON?: string;
  DEVICE_TOKEN?: string;
}
interface ServiceAccount {
  type?: string;
  project_id?: string;
  client_email?: string;
  private_key?: string;
}
const encoder = new TextEncoder();
const base64url = (bytes: Uint8Array): string =>
  btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const utf8Base64url = (value: string): string => base64url(encoder.encode(value));

function configuration(env: FcmSenderEnv): { project: string; account: ServiceAccount; key: string } {
  const project = env.FIREBASE_PROJECT_ID;
  if (!project || !/^[a-z][a-z0-9-]{4,29}$/.test(project) || !env.DEVICE_TOKEN || env.DEVICE_TOKEN.length < 32) {
    throw new Error("Firebase wake configuration incomplete");
  }
  let account: ServiceAccount;
  try { account = JSON.parse(env.FCM_SERVICE_ACCOUNT_JSON || ""); }
  catch { throw new Error("Firebase service-account credential not configured"); }
  if (account.type !== "service_account" || account.project_id !== project ||
      !account.client_email || !account.private_key || !account.private_key.includes("PRIVATE KEY")) {
    throw new Error("Firebase service-account credential invalid");
  }
  return { project, account, key: account.private_key };
}

async function googleAccessToken(account: ServiceAccount, privateKeyPem: string): Promise<string> {
  const keyBytes = Uint8Array.from(
    atob(privateKeyPem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s+/g, "")),
    character => character.charCodeAt(0)
  );
  const key = await crypto.subtle.importKey(
    "pkcs8", keyBytes, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]
  );
  const now = Math.floor(Date.now() / 1000);
  const header = utf8Base64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = utf8Base64url(JSON.stringify({
    iss: account.client_email,
    scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token",
    iat: now,
    exp: now + 3600
  }));
  const payload = header + "." + claims;
  const signature = base64url(new Uint8Array(await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5", key, encoder.encode(payload)
  )));
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: payload + "." + signature
    })
  });
  if (!response.ok) throw new Error("Google OAuth authorization failed (HTTP " + response.status + ")");
  const token = await response.json() as { access_token?: unknown };
  if (typeof token.access_token !== "string" || !token.access_token) {
    throw new Error("Google OAuth token response invalid");
  }
  return token.access_token;
}

async function signedWakeData(deviceToken: string): Promise<Record<string, string>> {
  const nonce = Array.from(crypto.getRandomValues(new Uint8Array(16)),
    value => value.toString(16).padStart(2, "0")).join("");
  const timestamp = String(Date.now());
  const key = await crypto.subtle.importKey(
    "raw", encoder.encode(deviceToken), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]
  );
  const mac = await crypto.subtle.sign("HMAC", key, encoder.encode("wake_v1:" + timestamp + ":" + nonce));
  const signature = Array.from(new Uint8Array(mac), value => value.toString(16).padStart(2, "0")).join("");
  return { command: "wake_v1", timestamp, nonce, signature };
}

/** Google accepting the message does not establish Android delivery or reconnection. */
export async function sendFcmWake(env: FcmSenderEnv, registrationToken: string): Promise<{ acceptedByFcm: true }> {
  if (!registrationToken || registrationToken.length > 4096) throw new Error("No valid device registration");
  const { project, account, key } = configuration(env);
  const oauthToken = await googleAccessToken(account, key);
  const data = await signedWakeData(env.DEVICE_TOKEN!);
  const response = await fetch(
    "https://fcm.googleapis.com/v1/projects/" + encodeURIComponent(project) + "/messages:send",
    {
      method: "POST",
      headers: { Authorization: "Bearer " + oauthToken, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: { token: registrationToken, android: { priority: "HIGH", ttl: "120s" }, data }
      })
    }
  );
  if (!response.ok) throw new Error("FCM rejected wake request (HTTP " + response.status + ")");
  return { acceptedByFcm: true };
}

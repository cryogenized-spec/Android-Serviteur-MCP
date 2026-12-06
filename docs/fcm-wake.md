# Firebase Cloud Messaging wake onboarding

The Android client has a user-controlled FCM receiver and can attempt to restore an authenticated, visible Serviteur connection after a high-priority FCM data message. **This is not a cloud deployment**, and the APK cannot receive FCM pushes without a Firebase project registered for package `org.serviteur.android`.

## Client setup

1. Create or reuse a Firebase project and register the Android app with package name `org.serviteur.android`.
2. Download its **client** `google-services.json`. Do not upload a service-account private key to the phone or GitHub.
3. Install the current ARM64 APK on the Redmi 15 4G.
4. Connect once and enable **Remember pairing securely on this device**. FCM wake is unavailable without saved pairing.
5. In the app, select **Import Firebase Android app configuration**, choose the client JSON, and tap **Enable FCM connection wake**.
6. Once registered, use the authenticated `wake_registration_token` MCP tool from a connected session to retrieve the target FCM token. The token is an address, not permission to send signed wake commands.

## Trusted sender protocol

A wake message must use FCM HTTP v1 with Android priority `HIGH` and TTL around 120 seconds. The data payload requires:

```json
{"command":"wake_v1","timestamp":"<current Unix milliseconds>","nonce":"<fresh random 16-byte hex>","signature":"<HMAC-SHA256 hex>"}
```

Signature input is UTF-8 `wake_v1:<timestamp>:<nonce>`, keyed with the device pairing's `DEVICE_TOKEN`, and encoded as lowercase hex. The receiver verifies freshness, signature and nonce replay protection before attempting a foreground reconnect. It does **not** restore screen-sharing permission, vault sharing or accessibility inspection state. The system can downgrade FCM priority or refuse a background foreground-service start, in which case a tap-to-open notification is used.

For a local smoke test, with Firebase's IAM-authorized OAuth access token available, run `node tools/send-wake.mjs` with `DEVICE_TOKEN`, `FCM_TOKEN`, `FIREBASE_PROJECT_ID` and `GOOGLE_ACCESS_TOKEN` supplied through environment variables. Do not commit those values.

## Limitations and deployment handoff

Cloudflare deployment, secure device-token registration, service-account OAuth lifecycle and automatic server-side push delivery are separate server integration tasks. Firebase and Google Play services must be available; HyperOS can restrict background execution and notification delivery. A successful HTTP 200 from FCM means Google accepted the message, not that Android started Serviteur. User can disable wake locally, deleting its registration token on a best-effort basis.

## Gateway-side sender (proposed gateway integration)

The gateway has four server-side MCP tools beyond the Android-native tool catalogue:

- `wake_gateway_register`: while the phone is connected and local FCM wake is enabled, obtain its registration token through the existing device tool and store it inside the private Durable Object. The token is not returned in the response.
- `wake_gateway_status`: report current WebSocket presence and whether a wake target is registered.
- `wake_device`: send a signed FCM HTTP v1 wake to the registered target. A positive response means **accepted by Google**, not necessarily delivered or reconnected.
- `wake_gateway_forget`: clear the gateway's stored FCM destination.

Only an MCP client holding the gateway's existing `MCP_TOKEN` can invoke these tools. `DEVICE_TOKEN` remains the separate, device-specific signing key. The Android OS can still refuse a background start; local user confirmation and Android permission gates remain in force.

The Worker reads `FIREBASE_PROJECT_ID` from its ordinary binding and `FCM_SERVICE_ACCOUNT_JSON` from an encrypted Cloudflare secret. The service-account JSON must identify a service account in that Firebase project with the **Firebase Cloud Messaging API Admin** role; it is not the public Android `google-services.json` file. Never commit a service-account JSON key, display it in a shared terminal transcript, or install it on the phone. Provision that server secret privately through Wrangler or the Cloudflare dashboard. Google OAuth access tokens are minted on demand with only the `firebase.messaging` scope, and FCM registration tokens are kept in Durable Object storage.

With the Android app installed, the owner must first connect manually, enable encrypted pairing, import its matching Firebase client configuration, and enable local FCM wake. Then the MCP client invokes `wake_gateway_register` once while connected. Later, `wake_device` may request reconnection; the FCM registration should be refreshed after app reinstall or push-token rotation. Disable wake on the handset and call `wake_gateway_forget` to remove the gateway destination.

The sender requires a real Firebase service-account credential and a live physical handset for the end-to-end smoke test. Passing unit tests alone does not prove FCM delivery.

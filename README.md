# Android Serviteur MCP

Native Kotlin Android companion + Cloudflare MCP gateway. The current implementation provides a user-started, authenticated WebSocket session with 86 Android-native MCP tools across diagnostics, physical sensors, contextual activity history, visible browser automation, native app integration, local vaults, file transfers, consented screen sharing and optional accessibility control. A separate set of four gateway-side MCP tools manages Firebase wake registration, status, explicit wake requests and deregistration.

## Build
- Android: JDK 17, Android SDK 37.2, Gradle 9.6.0 (AGP 9.5.3; built-in Kotlin with KGP 2.4.20). Run `cd android && gradle :app:assembleDebug`. CI also builds an APK.
- Gateway: Node.js 22+, `cd gateway && npm install && npm run check && npm run dev`.
- Deploy using `npx wrangler deploy` after configuring separate high-entropy secrets using `npx wrangler secret put DEVICE_TOKEN` and `npx wrangler secret put MCP_TOKEN`. Never commit secrets.
- On the phone, enter the deployed wss://.../device URL and DEVICE_TOKEN, then tap Connect. The foreground service keeps the session active while switching apps. Grant session notifications; disconnect from the application or its notification. Enable Remember pairing to save credentials encrypted with Android Keystore, or use Forget saved pairing to remove them.
- MCP endpoint: https://.../mcp. Use Authorization: Bearer MCP_TOKEN in a compatible MCP client. This prototype uses stateless JSON responses for Streamable HTTP; OAuth-based ChatGPT registration remains a later integration task.
- `GET /health` checks gateway availability without exposing device data.

## Scope
Current scope: user-started visible foreground session, optional encrypted pairing, on-demand device and sensor measurements. No boot restart, continuous sensor collection, root, cross-app access. FCM wake flow, expanded browser automation, ChatGPT OAuth registration and end-to-end testing remain future milestones.

## Capability expansion
The capability report lists supported hardware and tool names. CI checks the advertised MCP registry against the Android dispatch declarations. See docs/capabilities.md for the extension architecture and permission boundaries.

## Embedded browser
Open Serviteur browser from the Android home screen. It uses pinned GeckoView 161.0.20261130185826 with an independent app profile. With the foreground device session connected and the browser visible, MCP exposes browser_status, browser_navigate (HTTPS URL), browser_back, browser_forward, browser_reload and browser_stop. Navigation acceptance is not proof of page load; poll browser_status if needed. Query and fragment are omitted from returned page URLs. Viewport scrolling and JPEG screenshot capture are also supported while the Serviteur browser is visible. DOM, tabs, form actions and background browsing are not yet implemented.

## Obsidian vault
Select an existing vault folder in the Android app during an active session. Six vault tools support browsing directories, reading and creating Markdown, creating folders, and updating Markdown using the SHA-256 revision returned by a prior read. The folder remains yours and Obsidian can read the same files. Clear the shared vault or disconnect to end remote access. Cloud mirroring and attachment transfers are not implemented yet.

## Handset test target and file transfer
- Primary test target: Xiaomi Redmi 15 4G. CI produces an ARM64 APK and a universal APK; confirm `supportedAbis` on the actual handset.
- The local bubble-level screen operates without a gateway. Sensor and location accuracy depend on hardware and Android permissions. Location refresh is a cancellable foreground one-shot request, not continuous tracking.
- Read selected files in bounded byte ranges, or stage incoming files for verified local export via Android's document picker. Staged file verification and destination readback verification are distinct. No cloud-to-phone transfer pipeline is deployed.
- CI success means compilation and gateway tests, not physical handset or live service validation. See docs/handset-smoke-test.md.

## Remaining setup and on-device verification

The Android source is now structured for local physical-activity recording (permission gated), SQLite historical queries and deletion, Android MediaProjection screen captures (separate system consent and ongoing Stop notification), native application choosers, optional on-demand Android Accessibility-based screen interaction (manual Settings activation plus a separate local toggle), and optional Firebase Cloud Messaging wake. The screen control service does not inspect or log events automatically.

To enable FCM, import a matching Firebase Android client configuration on the handset and save encrypted pairing; see [FCM wake instructions](docs/fcm-wake.md). The FCM gateway sender and private registration code are available in development; deployment, service-account secret configuration and live handset validation remain separate steps.

**Build success does not mean a real Redmi 15 4G has been tested.** Follow the [handset smoke-test matrix](docs/handset-smoke-test.md) to validate Android system permissions, UI navigation, screenshot delivery, file sharing, activity recognition, HyperOS background management and FCM delivery. Cloudflare Worker deployment, MCP OAuth registration and end-to-end ChatGPT connector validation are still deferred.

## Personal physical history controls
The user controls how much history is retained locally (1–365 days; initially 30), with an upper bound of 10,000 observations. The phone presents a retention selector and a confirmation dialog to delete everything. Authorized MCP tools may query or erase history and, only when explicitly requested, record device orientation, a recent permitted location fix or a manual observation. The activity classifier remains opt-in. These measurements describe a device and probabilistic classification, **not** a verified human direction, intent or activity duration.

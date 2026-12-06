# Android Serviteur MCP

Native Kotlin Android companion + Cloudflare MCP gateway. The current implementation provides a user-started, authenticated WebSocket session with ten read-only device and sensor tools.

## Build
- Android: JDK 17, Android SDK 35, Gradle 8.9. Run `cd android && gradle :app:assembleDebug`. CI also builds an APK.
- Gateway: Node.js 22+, `cd gateway && npm install && npm run check && npm run dev`.
- Deploy using `npx wrangler deploy` after configuring separate high-entropy secrets using `npx wrangler secret put DEVICE_TOKEN` and `npx wrangler secret put MCP_TOKEN`. Never commit secrets.
- On the phone, enter the deployed wss://.../device URL and DEVICE_TOKEN, then tap Connect. The foreground service keeps the session active while switching apps. Grant session notifications; disconnect from the application or its notification. Enable Remember pairing to save credentials encrypted with Android Keystore, or use Forget saved pairing to remove them.
- MCP endpoint: https://.../mcp. Use Authorization: Bearer MCP_TOKEN in a compatible MCP client. This prototype uses stateless JSON responses for Streamable HTTP; OAuth-based ChatGPT registration remains a later integration task.
- `GET /health` checks gateway availability without exposing device data.

## Scope
Phase 3: user-started visible foreground session, optional encrypted pairing, on-demand device and sensor measurements. No boot restart, continuous sensor collection, root, browser automation or cross-app access. FCM wake flow, GeckoView, ChatGPT OAuth registration and end-to-end testing remain future milestones.

## Capability expansion
The ten tools are device_status, battery_status, network_status, storage_status, display_status, memory_status, device_capabilities, sensors_list, sensors_snapshot and orientation_get. See docs/capabilities.md for the extension architecture and permission boundaries.

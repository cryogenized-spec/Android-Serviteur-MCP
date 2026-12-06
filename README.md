# Android Serviteur MCP

Native Kotlin Android companion + Cloudflare MCP gateway. Phase 1 is a user-started, authenticated WebSocket session with two read-only tools: device_status and battery_status.

## Build
- Android: JDK 17, Android SDK 35, Gradle 8.9. Run `cd android && gradle :app:assembleDebug`. CI also builds an APK.
- Gateway: Node.js 22+, `cd gateway && npm install && npm run check && npm run dev`.
- Deploy using `npx wrangler deploy` after configuring separate high-entropy secrets using `npx wrangler secret put DEVICE_TOKEN` and `npx wrangler secret put MCP_TOKEN`. Never commit secrets.
- On the phone, enter the deployed wss://.../device URL and DEVICE_TOKEN, then tap Connect. The session closes when leaving the activity. Credentials are not persisted in phase 1.
- MCP endpoint: https://.../mcp. Use Authorization: Bearer MCP_TOKEN in a compatible MCP client. This prototype uses stateless JSON responses for Streamable HTTP; OAuth-based ChatGPT registration remains a later integration task.
- `GET /health` checks gateway availability without exposing device data.

## Scope
Phase 1: manual session, device model/Android version and battery information only. No root, polling, background service, browser automation or sensitive identifiers. Later milestones: secure pairing/credential storage, FCM user-visible wake flow, GeckoView browser integration, ChatGPT OAuth integration and end-to-end testing.

## Capability expansion
The initial seven tools are device_status, battery_status, network_status, storage_status, display_status, memory_status and device_capabilities. See docs/capabilities.md for the extension architecture and permission boundaries.

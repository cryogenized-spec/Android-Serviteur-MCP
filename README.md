# Android Serviteur MCP

Native Kotlin Android companion + Cloudflare MCP gateway. The current implementation provides a user-started, authenticated WebSocket session with 37 MCP tools across diagnostics, sensors, browser navigation, native Android operations and local Markdown vault access.

## Build
- Android: JDK 17, Android SDK 37.2, Gradle 9.6.0 (AGP 9.5.3; built-in Kotlin with KGP 2.4.20). Run `cd android && gradle :app:assembleDebug`. CI also builds an APK.
- Gateway: Node.js 22+, `cd gateway && npm install && npm run check && npm run dev`.
- Deploy using `npx wrangler deploy` after configuring separate high-entropy secrets using `npx wrangler secret put DEVICE_TOKEN` and `npx wrangler secret put MCP_TOKEN`. Never commit secrets.
- On the phone, enter the deployed wss://.../device URL and DEVICE_TOKEN, then tap Connect. The foreground service keeps the session active while switching apps. Grant session notifications; disconnect from the application or its notification. Enable Remember pairing to save credentials encrypted with Android Keystore, or use Forget saved pairing to remove them.
- MCP endpoint: https://.../mcp. Use Authorization: Bearer MCP_TOKEN in a compatible MCP client. This prototype uses stateless JSON responses for Streamable HTTP; OAuth-based ChatGPT registration remains a later integration task.
- `GET /health` checks gateway availability without exposing device data.

## Scope
Phase 4: user-started visible foreground session, optional encrypted pairing, on-demand device and sensor measurements. No boot restart, continuous sensor collection, root, cross-app access. FCM wake flow, expanded browser automation, ChatGPT OAuth registration and end-to-end testing remain future milestones.

## Capability expansion
The ten tools are device_status, battery_status, network_status, storage_status, display_status, memory_status, device_capabilities, sensors_list, sensors_snapshot and orientation_get. See docs/capabilities.md for the extension architecture and permission boundaries.

## Embedded browser
Open Serviteur browser from the Android home screen. It uses pinned GeckoView 161.0.20261130185826 with an independent app profile. With the foreground device session connected and the browser visible, MCP exposes browser_status, browser_navigate (HTTPS URL), browser_back, browser_forward, browser_reload and browser_stop. Navigation acceptance is not proof of page load; poll browser_status if needed. Query and fragment are omitted from returned page URLs. DOM, tabs, screenshot, form actions and background browsing are not yet implemented.

## Obsidian vault
Select an existing vault folder in the Android app during an active session. Six vault tools support browsing directories, reading and creating Markdown, creating folders, and updating Markdown using the SHA-256 revision returned by a prior read. The folder remains yours and Obsidian can read the same files. Clear the shared vault or disconnect to end remote access. Cloud mirroring and attachment transfers are not implemented yet.

# Physical handset smoke test

Target: Xiaomi Redmi 15 4G, Android/HyperOS; use the ARM64 debug artifact after confirming OS ABI support. CI builds and gateway argument tests do not establish physical-device interoperability.

## Offline launch (no Cloudflare deployment required)

1. Verify APK installation and launch. Record Android version, visible errors and build commit.
2. Open the Serviteur browser; navigate manually to an ordinary HTTPS page, back, forward and reload. Close and reopen it. Note crashes, blank rendering or keyboard issues.
3. Open the local bubble level. Place the phone screen-up on a stable surface, rotate it 180 degrees on that surface, then raise one edge slightly. Verify the bubble responds and invalid readings are shown when the phone is turned screen-down. Close the level; verify the app is responsive.
4. Rotate the handset and return to the app. Check for crashes or lost connection-setting fields. Test pairing persistence only with a test credential.

## Connected smoke test (requires separately authorized gateway and test pairing)

Use a disposable test endpoint and test files, not production credentials or sensitive documents. Verify the active-session notification and Disconnect action.

| Area | Test | Expected |
|---|---|---|
| Capability report | device_capabilities | Supported ABI list includes the installed APK architecture; reported tool names match gateway registry. |
| Transport | Connect, disconnect, reconnect | Clear state transitions, no phantom socket, no tool results after disconnection. |
| Sensors | sensors_list, sensor_read, sensor_sample | Missing sensors reported accurately; actual sample count/timing and units supplied. |
| Orientation | orientation_get, compass_get, level_measure | Magnetic heading and physical device axes distinguished from true north/body direction. |
| Location | Deny permission; then grant approximate permission if desired | Permission denial handled; no acquisition or precise result without corresponding Android grant. |
| Location | With permission, request one fix, poll status, leave activity | Status changes without blocking UI; acquisition cancels on pause; reported age distinguishes a recent cached fix. |
| Browser | browser_status, browser_navigate, browser_scroll, browser_screenshot | Image content visible; no screenshot after browser is hidden; page-load failure reported. |
| App integration | apps_list, app_open using a benign installed app | Native launcher opens the selected app; protected content remains unavailable. |
| Vault | Select a disposable Markdown directory, create/read/update a note | SHA-256 round-trip; stale revision rejected; clear/disconnect ends access. |
| Read file | Select a disposable binary file and read consecutive chunks | Byte count, offsets and reconstructed hash match source. |
| Receive file | Begin/chunk/finish with a disposable small file; save using local picker | Reject wrong offsets/checksum; export success and destination verification state reported. |
| Transfer failure | Disconnect during a test export; try inaccessible provider | UI stays responsive; failed or partial destination is reported; stage no longer shared. |
| Session | Switch Wi-Fi/mobile data, lock screen, background app, resume | Document actual HyperOS behavior; no claims of automatic reconnect. |

## Record

- Build commit, APK architecture, Android/HyperOS version and reproduction steps.
- Actual versus expected result, timestamps and redacted errors.
- No tokens, account identifiers, personal files, coordinates or private screen contents in public issues.
- Mark each case passed, failed, unsupported or not run. Keep build validation separate from runtime validation.

## Phase 15 high-capability tests

These require the physical Redmi 15 4G, a private test Firebase Android project (for push), a local user approving Android UI permissions and an authenticated development MCP gateway. A passing CI job does **not** substitute for them.

| Integration | Actions and acceptance criteria |
|---|---|
| GeckoView tabs | Open two tabs, independently navigate, switch back, close a hidden tab and then the current tab; verify independent titles, history, visible page port and no crash |
| GeckoView uploads | Select a small benign file through a site's file input and Android ACTION_OPEN_DOCUMENT; verify selected file reaches the page, then cancel an upload |
| GeckoView downloads | Download a public HTTPS test attachment; confirm Android DownloadManager notification. Test an authenticated attachment separately and mark unsupported if cookies cannot transfer |
| Native interoperability | Share selected document and text, open via compatible app, create an SMS or email draft and open a map; ensure the app chooser appears and nothing is sent automatically |
| MediaProjection | Deny then approve the OS screen-capture prompt, confirm ongoing Stop notification and image response, revoke using Android's screen sharing control, lock screen and verify no screenshot leaks |
| Accessibility | Leave local control off and verify rejection. Turn it on locally, enable Android Accessibility in Settings, inspect a non-sensitive test app, click and fill non-password control, change window and verify old IDs are invalid |
| Accessibility secrets | Open a login test page with password field. Verify password text and editable field values are not returned, and fill refuses password fields |
| Activity classification | Deny/grant ACTIVITY_RECOGNITION, start recognition from the phone, record a short walk and stationary segment; query values with timestamps and confidence. Stop and verify no further new observations |
| History | Query/summary local data, confirm no positions or app usage are stored, clear it, and verify it stays cleared after app relaunch |
| FCM | Import matching client JSON, enable with saved encrypted pairing, acquire FCM token, send signed high-priority test push. Verify reconnect or user-tappable fallback, reject bad HMAC/old timestamp/replayed nonce, and disable |
| HyperOS | Switch Wi-Fi/mobile data, use battery saver, lock device, test service reconnection and push delivery; record OS exemptions/configuration explicitly rather than assuming |
| Security cleanup | Disconnect during sharing, while an activity subscription is running, and during file transfer. Verify screen capture stops, access references expire, and no hidden background recorder restarts |

Important: High-priority FCM delivery may be downgraded. MediaProjection consent cannot be silently replayed. Accessibility must be enabled in Android Settings and activated locally. A limited/missing accessibility tree is an Android/app restriction, not proof of a Serviteur connection failure.

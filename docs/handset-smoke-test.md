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

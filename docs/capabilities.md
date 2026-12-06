# Capability architecture

The MCP gateway is client-independent. Each tool must have a stable name, precise description, JSON input schema, result/error contract and matching Android implementation. Do not publish unimplemented tools. Prefer native Android APIs to screen automation wherever possible.

| Module | Proposed capabilities | State |
|---|---|---|
| Device | Model, battery, network, storage, display, memory, feature discovery | Phase 2 build passed; hardware validation pending |
| App navigation | Launcher-visible app discovery and launch, native settings panels | Phase 5 implemented; build and handset testing pending |
| Browser | Visible independent GeckoView session, status, navigate, back, forward, reload, stop; tabs, DOM and screenshot later | Phase 4 source implemented; build and handset validation pending |
| Cross-app interaction | User-initiated visible sessions, supported accessibility UI semantics and OS-mediated capture; honor protected windows, password fields and device lock | Planned; permission and platform compatibility review required |
| Files | User-selected document metadata and bounded UTF-8 text reading through system picker | Phase 5 implemented; directory and binary transfer not implemented |
| Notifications | Serviteur notification status and local message posting | Phase 5 implemented; other-app notification content not exposed |
| Settings | Audio state, screen state, battery saver, thermal diagnostics, native settings panels and haptics | Phase 5 implemented |
| Sensors | Hardware inventory, one-shot motion/environment readings, pitch/roll/magnetic heading and gravity-based level | Phase 2 build passed; hardware validation pending; location and background history planned |
| Transport | Authenticated device registration, foreground session lifecycle, FCM notification wake-up, secure credential storage | User-started foreground service and optional encrypted pairing implemented in Phase 3 source; runtime validation pending; FCM and registration planned |
| MCP interoperability | Protocol negotiation, schema validation, structured errors, OAuth registration and client testing | Bearer-token HTTP with validated browser URL argument and end-to-end argument forwarding; OAuth and client testing planned |

GeckoView is an embedded browser with its own profile, not a direct controller for already installed Firefox or Chrome. Installed applications can be addressed through Android-supported intents or permitted UI interaction; an app's private storage and protected content remain inaccessible. WhatsApp native interaction requires a supported app surface and user-granted access, and must be tested separately. No arbitrary shell, root, silent permission grants, lock-screen bypass or private app database access.

Phase 3 moves the socket and tool execution into a private foreground service. Notification permission is required by the application so the ongoing session and Disconnect action are visible. Android 14+ uses the specialUse foreground service type for this user-started session; Play distribution policy compatibility has not been assessed. The service does not restart on boot or after termination, and stops on connection failure. Active sessions send a WebSocket keepalive every 60 seconds; there is no background sensor polling. Optional pairing uses Android Keystore AES-256-GCM encryption with random IVs; credentials are excluded from backups and tool output. Forgetting the pairing also stops the service; server-side token revocation requires rotating the gateway secret. This is not yet a negotiated registration or OAuth flow.

Use the on-device capability report to distinguish implemented tools from hardware features. External client authorization and Android permission grants are independent. Cloudflare only routes requests and replies; rendering and app execution happen on the phone.

## Physical intelligence and personal context

The initial sensor tools are `sensors_list`, `sensors_snapshot`, and `orientation_get`. Samples are acquired on demand during a manually connected foreground session and released after a short observation window. Missing sensors and timeouts are reported; Android natural device axes and sample age are included. Magnetic heading is not true north, device orientation is not gaze, and accelerometer-only level estimates require a stationary device. Phase 5 adds a foreground-only cached location reading after Android permission has been granted. Cached fixes include age and accuracy; no fix is fabricated. No background history or continuous tracking is implemented. Sensor samples are not intentionally stored on the device or gateway.

Future phases: local time-window features and activity transitions; opt-in location observations with Android permissions; locally stored, inspectable routines with provenance, confidence and correction/export/deletion; user-controlled companion check-ins; resource accounting. Do not treat missing readings or unusual routines as evidence of distress. The intended beneficiary is the device owner, not advertising or third-party profiling. Persistent collection and companion event delivery require separate lifecycle and interoperability testing.

## Native tool contracts (Phase 5)

The gateway advertises 31 implemented tool names, with 15 added in Phase 5. Native Android permissions, foreground activity restrictions and the system document picker govern access. A selected document is scoped to the running session, and its reference is cleared at disconnect. Camera inventory contains hardware characteristics, not images. Location is a cached fix, not active GNSS acquisition. Notification tools act only on Serviteur's own notification channel. Launch requests identify installed launcher-visible apps, not arbitrary components or shell commands. Opening a settings panel is not equivalent to changing protected settings. Other-app content and arbitrary screen control are not implemented; app-specific integrations and user-approved screen sharing need separate design and testing.

## Integrated Obsidian vault (Phase 6)

The separate Obsidian Serviteur initiative is consolidated into Android Serviteur for ongoing development; no earlier project resources are deleted. Select a vault using Android ACTION_OPEN_DOCUMENT_TREE while connected. The current local bridge exposes status, directory listing, Markdown read/create/update and directory creation. Access is session-scoped and cleared on disconnect. Hidden folders (including .obsidian) and executable content are not modified. Updates require the hash returned by a prior read and perform read-back verification; external concurrent edits and non-atomic provider writes remain a limitation. The 64 KiB text-transfer bound is an initial transport limit; larger and binary files need chunked transfers. No background sync, cloud mirror, automatic conflict merge or deletion is implemented. Future shared architecture: stable note IDs, revisions, content hashes, change cursor, conflict records, tombstones and optional binary storage. Google Drive access remains independently authorised through its connector or Android document provider grants; Android does not supply Google account tokens to Serviteur.

## Phase 7: selected-document transfer and handset diagnostics

The selected-file chunk tool reads up to 64 KiB per call using the document provider's seekable file descriptor, with explicit offset, base64 encoding and a SHA-256 chunk checksum. Non-seekable providers are unsupported. This is a read-only transfer primitive, not yet an upload or cross-connector transfer pipeline. The selected document is cleared when the service is destroyed. The capability report now includes supported ABIs and device model. Primary physical test target: Xiaomi Redmi 15 4G, ARM64 build subject to on-device ABI confirmation. No Cloudflare deployment is included.

## Phase 8: Incoming document staging

Five incoming file tools add begin/chunk/finish/status/cancel. One transfer at a time is staged in private cache with sequential offsets, a 64 KiB chunk size and a 128 MiB initial implementation bound. SHA-256 verifies the full staged file before export. The owner selects the final destination via ACTION_CREATE_DOCUMENT; the MCP client cannot choose an arbitrary destination. Save runs off the UI thread, and the staged file is removed after successful provider write or session teardown. A failed provider write may leave a partial destination; the local export does not yet verify destination readback. There is no direct Google Drive transfer pipeline, persistence across sessions or background synchronisation.

## Phase 9 and 10: Browser and physical measurements

Phase 9 adds a visible GeckoView viewport screenshot (JPEG image response, maximum 1280 px longest edge) and viewport-relative scroll. Phase 10 adds four read-only physical tools: `sensor_read`, `sensor_sample`, `level_measure`, and `compass_get`. Standard sensor keys match the existing inventory; manufacturer-specific sensors remain discoverable but not directly readable by these contracts. The sample window is 100–3000 ms at a requested 1–50 Hz; Android may deliver a different rate or no events, and measured span and rate are returned. Each observation unregisters its listener, with no automatic or persistent collection. The compass reports magnetic device orientation, not body direction or true north. The level reports physical tilt relative to horizontal, not instrument-grade calibration.

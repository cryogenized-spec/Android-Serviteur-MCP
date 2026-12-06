# Capability architecture

The MCP gateway is client-independent. Each tool must have a stable name, precise description, JSON input schema, result/error contract and matching Android implementation. Do not publish unimplemented tools. Prefer native Android APIs to screen automation wherever possible.

| Module | Proposed capabilities | State |
|---|---|---|
| Device | Model, battery, network, storage, display, memory, feature discovery | Phase 2 build passed; hardware validation pending |
| App navigation | User-authorized app opening, Android intents, share targets | Planned |
| Browser | Visible independent GeckoView session, status, navigate, back, forward, reload, stop; tabs, DOM and screenshot later | Phase 4 source implemented; build and handset validation pending |
| Cross-app interaction | User-initiated visible sessions, supported accessibility UI semantics and OS-mediated capture; honor protected windows, password fields and device lock | Planned; permission and platform compatibility review required |
| Files | Storage Access Framework grants, app-owned files, metadata and transfers | Planned |
| Notifications | User-enabled Android notification access, scoped app integration | Planned |
| Settings | Read permitted settings, open native settings panels; supported changes through Android APIs | Planned |
| Sensors | Hardware inventory, one-shot motion/environment readings, pitch/roll/magnetic heading and gravity-based level | Phase 2 build passed; hardware validation pending; location and background history planned |
| Transport | Authenticated device registration, foreground session lifecycle, FCM notification wake-up, secure credential storage | User-started foreground service and optional encrypted pairing implemented in Phase 3 source; runtime validation pending; FCM and registration planned |
| MCP interoperability | Protocol negotiation, schema validation, structured errors, OAuth registration and client testing | Bearer-token HTTP with validated browser URL argument and end-to-end argument forwarding; OAuth and client testing planned |

GeckoView is an embedded browser with its own profile, not a direct controller for already installed Firefox or Chrome. Installed applications can be addressed through Android-supported intents or permitted UI interaction; an app's private storage and protected content remain inaccessible. WhatsApp native interaction requires a supported app surface and user-granted access, and must be tested separately. No arbitrary shell, root, silent permission grants, lock-screen bypass or private app database access.

Phase 3 moves the socket and tool execution into a private foreground service. Notification permission is required by the application so the ongoing session and Disconnect action are visible. Android 14+ uses the specialUse foreground service type for this user-started session; Play distribution policy compatibility has not been assessed. The service does not restart on boot or after termination, and stops on connection failure. Active sessions send a WebSocket keepalive every 60 seconds; there is no background sensor polling. Optional pairing uses Android Keystore AES-256-GCM encryption with random IVs; credentials are excluded from backups and tool output. Forgetting the pairing also stops the service; server-side token revocation requires rotating the gateway secret. This is not yet a negotiated registration or OAuth flow.

Use the on-device capability report to distinguish implemented tools from hardware features. External client authorization and Android permission grants are independent. Cloudflare only routes requests and replies; rendering and app execution happen on the phone.

## Physical intelligence and personal context

The initial sensor tools are `sensors_list`, `sensors_snapshot`, and `orientation_get`. Samples are acquired on demand during a manually connected foreground session and released after a short observation window. Missing sensors and timeouts are reported; Android natural device axes and sample age are included. Magnetic heading is not true north, device orientation is not gaze, and accelerometer-only level estimates require a stationary device. This version collects no location or background history and stores no sensor samples on the device or gateway intentionally.

Future phases: local time-window features and activity transitions; opt-in location observations with Android permissions; locally stored, inspectable routines with provenance, confidence and correction/export/deletion; user-controlled companion check-ins; resource accounting. Do not treat missing readings or unusual routines as evidence of distress. The intended beneficiary is the device owner, not advertising or third-party profiling. Persistent collection and companion event delivery require separate lifecycle and interoperability testing.

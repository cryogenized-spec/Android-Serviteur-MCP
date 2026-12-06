# Capability architecture

The MCP gateway is client-independent. Each tool must have a stable name, precise description, JSON input schema, result/error contract and matching Android implementation. Do not publish unimplemented tools. Prefer native Android APIs to screen automation wherever possible.

| Module | Proposed capabilities | State |
|---|---|---|
| Device | Model, battery, network, storage, display, memory, feature discovery | Implemented in source; pending build/runtime validation |
| App navigation | User-authorized app opening, Android intents, share targets | Planned |
| Browser | GeckoView session navigation, tabs, page structure, page actions, screenshot | Planned |
| Cross-app interaction | User-initiated visible sessions, supported accessibility UI semantics and OS-mediated capture; honor protected windows, password fields and device lock | Planned; permission and platform compatibility review required |
| Files | Storage Access Framework grants, app-owned files, metadata and transfers | Planned |
| Notifications | User-enabled Android notification access, scoped app integration | Planned |
| Settings | Read permitted settings, open native settings panels; supported changes through Android APIs | Planned |
| Sensors | Available sensor and location APIs with applicable runtime grants | Planned |
| Transport | Authenticated device registration, foreground session lifecycle, FCM notification wake-up, secure credential storage | Manual session prototype only |
| MCP interoperability | Protocol negotiation, schema validation, structured errors, OAuth registration and client testing | Basic bearer-token HTTP prototype only |

GeckoView is an embedded browser with its own profile, not a direct controller for already installed Firefox or Chrome. Installed applications can be addressed through Android-supported intents or permitted UI interaction; an app's private storage and protected content remain inaccessible. WhatsApp native interaction requires a supported app surface and user-granted access, and must be tested separately. No arbitrary shell, root, silent permission grants, lock-screen bypass or private app database access.

A foreground session must remain visibly active when switching apps; phase-one Activity currently disconnects on stop, so this lifecycle needs revision before cross-app tools are implemented.

Use the on-device capability report to distinguish implemented tools from hardware features. External client authorization and Android permission grants are independent. Cloudflare only routes requests and replies; rendering and app execution happen on the phone.

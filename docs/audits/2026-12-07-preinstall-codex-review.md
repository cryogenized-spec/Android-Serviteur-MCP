# Android Serviteur MCP — pre-installation independent audit brief (2026-12-07)

**Purpose:** Request an independent, exhaustive source-to-deployment audit by Codex **before any physical handset installation is declared production-ready**. This is a review-only handoff, not a request to silently redesign, merge, deploy or add paid services.

## Identifiers / evidence

- Repo: `cryogenized-spec/Android-Serviteur-MCP`; baseline merged main commit `e992dd9642e7910ef8e69be74280c4705eab82a3`, successful GitHub Actions push run `47678161521`.
- Gateway: `android-serviteur-mcp.cryogenized.workers.dev` (paths `/health`, `/mcp`, `/device`), Cloudflare Worker `android-serviteur-mcp`.
- Live Cloudflare API inspection on 2026-12-07: current deployment version `fcdd253f-5e8a-4345-a525-b0cdb9dbab39` receives 100% traffic. The `DEVICE` Durable Object binding targets `DeviceSession` with a provisioned namespace.
- Cloudflare binding names verified without reading secret values: `DEVICE_TOKEN`, `MCP_TOKEN`, `FCM_SERVICE_ACCOUNT_JSON` as `secret_text`; `FIREBASE_PROJECT_ID` as plain text `android-serviteur-mcp`.
- **The actual deployed Worker source was retrieved** from the Cloudflare scripts endpoint: it includes `native-tool-schema.js`, `tool-arguments.js`, `fcm.js` and all four gateway wake tools. Exactly **90 uniquely named tool declarations, zero duplicates** (16 base, 70 Android-native, 4 gateway wake).
- Firebase project: `android-serviteur-mcp`, Android package `org.serviteur.android`, Firebase Android app registered, `google-services.json` obtained on the owner's laptop, `fcm.googleapis.com` confirmed enabled by owner-supplied CLI output. Dedicated service account `serviteur-fcm` has `roles/firebasecloudmessaging.admin`; its private credential was uploaded into the Worker secret by Wrangler and is not stored in the repo.
- The Android Gradle dependencies include `firebase-messaging` only; **no Firebase Cloud Storage bucket, Cloud Firestore database or storage SDK is evidenced or required for the current FCM wake design**. Cloud Storage for Firebase now requires Blaze billing for new default buckets. Do not create buckets, databases, service accounts or billing links as an audit side effect.
- The Android ARM64 artifact was built in GitHub Actions, but no user-device installation, actual WebSocket pairing or FCM delivery has been independently tested. Do not conflate build/artifact generation with a successful end-to-end test.

## High-priority independent review requests

1. **Complete source registry parity**: enumerate all 90 server tools and verify each exactly matches its argument validation, gateway routing, Android session dispatcher, local permissions, foreground requirements and actual implementation. Compare `gateway/src/index.ts`, `native-tool-schema.ts`, `tool-arguments.ts`, `android/.../NativeTools.kt`, `SessionService.kt` and browser/vault services. Identify unreachable, duplicated, undeclared, misrouted or lying tools. Check inputSchemas strictly match validation and outputs.
2. **Live deployment fidelity**: compare the Cloudflare API-uploaded JavaScript modules against the committed TypeScript entrypoint, including all four modules. The initial deployment used manual TS-to-JS transformation through the Cloudflare connector rather than a reproducible Wrangler bundle, which is a reproducibility/regression risk. Recommend an idempotent deploy artifact with immutable commit provenance. A green CI dry run does not independently establish the live upload matches it.
3. **Gateway and MCP protocol**: verify stateless JSON-RPC message semantics, MCP initialization/negotiation, tool listing, error handling and response payloads (including image content). Check `Origin` rejection, bearer token authentication, absence of OAuth/dynamic client registration, and whether ChatGPT can add this connector without an OAuth layer. Do not assert ChatGPT MCP connectivity until a real authenticated client completes initialization and tools/list.
4. **WebSocket and Durable Object safety**: test connection lifecycle, duplicate sockets, reconnect, hibernation assumptions, message correlation, unsolicited results, timeouts, storage scope, request validation, session disconnect, denial-of-service and permission leaks. Review static singleton `idFromName("primary")` semantics.
5. **Firebase wake chain**: inspect `fcm.ts` alongside `WakeConfig.kt`, `PairingStore.kt`, and `docs/fcm-wake.md`. Verify service-account JWT/RS256 OAuth exchange, scoped access, FCM v1 endpoint, FCM recipient token registration and persistence, exactly correct HMAC payload, timestamp/nonce validation, replay resistance, error reporting, token rotation, disable/forget, and Android/HyperOS background-start behavior. Unit tests mock Google; the real FCM call and handset wake remain untested. Avoid revealing secrets in logs, tool results or CI.
6. **Android build/app consistency**: inspect correct applicationId/package/ABI/targetSdk, APK signing strategy, installed dependencies, runtime Firebase config import, Android notification permissions, wake opt-in and foreground service restrictions, local encryption with Keystore, screen-sharing/accessibility consent, local vault, file transfer, browser interactions, and privacy boundaries.
7. **Storage architecture**: separate Cloudflare Durable Object SQLite persistence (FCM target only), Android on-device local storage, Firebase Cloud Messaging, Cloud Firestore and Cloud Storage for Firebase. Explicitly state which are currently implemented, provisioned, necessary, or unnecessary. Do not require Blaze/paid Firebase storage if Messaging already meets the design.
8. **Security and release readiness**: do not treat secret binding presence as proof of valid Google credentials; validate via an authorized test only. Recheck unauthorized access after the latest upload, test authenticated MCP calls without leaking tokens, verify no hidden persistence or background activity, check log exposure, package provenance, version consistency, and clear acceptance gates.
9. **Deployment and test automation**: propose repeatable source-to-live diff verification, CI assertions on 90 tool names (and Android counterpart), authenticated gateway integration tests using safe ephemeral testing credentials, FCM mock contract and E2E physical Redmi 15 4G testing. Identify concrete failing cases with filename/line references and prioritize severity.

## Review deliverables required from Codex

- **Findings first**, ranked Critical/High/Medium/Low, with exact file/line references, proof or a reproducible test, practical impact and narrowly scoped fix. Distinguish confirmed defects from risk hypotheses and from untested assumptions.
- A **90-tool coverage matrix** with advertised / validated / dispatched / handset-tested columns, plus the four gateway-only operations.
- A **deployment parity report** (GitHub main vs deployed modules, secret bindings metadata, expected API endpoints, durable object storage).
- A **Firebase and storage report** explicitly distinguishing FCM from Firestore and Cloud Storage, current provisioning, costs and next safe checks.
- A **minimal remediation plan with tests**, no unrelated restrictions, no destructive operations, no paid services, no secret exposure and no production changes without an auditable PR.
- A binary **ready-for-phone-smoke-test** judgment versus **production-ready** judgment, with evidence and blockers.

### Audit status at handoff

Verified: source compilation/CI succeeded; 90 unique tool *declarations* in live Cloudflare script; DO namespace, 100% deployment traffic, Firebase project binding, three encrypted secret names. Unverified: full source-to-build reproducibility, runtime authenticated /mcp initialization/tools/list, valid live Google OAuth exchange, FCM delivery, physical handset pairing/operation, OAuth-based ChatGPT connector registration. Firebase Cloud Storage and Firestore are **not** configured nor needed by the currently implemented gateway.

**Do not claim tool functionality, live FCM delivery or production readiness based only on these static/API checks.**

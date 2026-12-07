# Post-remediation independent verification — Android Serviteur v0.1.1

Date: 2026-12-07. This is a **review-only** request; no production changes are proposed in this branch.

## Source to audit

- **Corrected main commit:** `50f997fe1f8b5eb275433bf816bf2811eb649383`.
- **Original audit findings:** [PR #2](https://github.com/cryogenized-spec/Android-Serviteur-MCP/pull/2), 10 findings (3 P1, 7 P2).
- **Remediation merged:** [PR #3](https://github.com/cryogenized-spec/Android-Serviteur-MCP/pull/3).
- **New Android build:** v0.1.1 ARM64, Android + gateway GitHub Actions CI passed.
- **Cloudflare:** new gateway upload accepted and registered as 100% traffic; 90 unique tool declarations and the existing `DEVICE`, `DEVICE_TOKEN`, `MCP_TOKEN`, `FCM_SERVICE_ACCOUNT_JSON`, `FIREBASE_PROJECT_ID` bindings verified by Cloudflare metadata API.
- **Tests added:** `gateway/test/gateway-concurrency.test.mjs` (behavior), `gateway/test/codex-remediations.test.mjs` (structural guards).

## Independent Codex audit requested

Examine the **actual corrected source and original PR #3 diff**, not only this documentation change. Do not infer resolved solely from green CI.

1. **P1 notification visibility:** confirm every FCM/service and reconnect entry enforces Android notification permission, global notifications, and foreground channel visibility. Consider revocation mid-session, error paths, and Android's notification UI behavior.
2. **P1 vault/document sharing:** analyze synchronization and atomicity of generation counters against slow content providers and user revocation. Check all create, update, write, restore, read, and final-send paths; explicitly flag any residual time-of-check/time-of-use windows.
3. **P2 queue/timeout:** verify serial execution and completion ordering, a timeout never permits a later queued mutation, and disconnected messages cannot be accepted in a replacement session.
4. **P2 socket closure:** verify matching close handshake under Cloudflare Workers compatibility date `2025-06-01`.
5. **P2 FCM registration forget race:** verify atomic generation check against concurrent writes and multiple registrations, plus token rotation.
6. **P2 FCM nonce replay:** verify acceptance window, saturation behavior, duplicate detection, and bounded memory.
7. **P2 browser same-document navigation:** verify `page.js` reconnection, port metadata, consent invalidation, and origin restrictions; find any cases that break document control after `pushState` or hash changes.
8. **P2 Firebase config reset:** validate disabled-only reset, proper FirebaseApp initialization, safe re-import, and preservation of encrypted pairing/local history.
9. **P2 activity times:** confirm provider detection time is used, receipt time separately stored, and no schema assumptions violated.
10. **Deployment/source parity and completeness:** ensure all 90 MCP tools are advertised, validated, dispatched, and supported; identify any broken tool paths. CI and presence of compiled strings are *not* runtime proofs.
11. **Firebase and spending:** verify only FCM required. Do not create Firebase Cloud Storage/Firestore or enable Blaze/Google Cloud billing. Cost and billing-account status remain an independent external verification.

Deliver a finding-first, severity-ranked report with file:line, reproducible evidence, and separate verdicts for **safe for controlled handset smoke test** and **production-ready**. If you cannot verify end-to-end Google OAuth/FCM delivery and physical handset behavior, say so. Recommend narrow follow-up PRs for discovered defects; do not silently modify, deploy, or create billable services.

No production or Google account changes are authorized by this request.

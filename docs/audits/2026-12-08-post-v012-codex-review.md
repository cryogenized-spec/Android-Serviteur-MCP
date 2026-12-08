# Codex third-pass independent audit — Android Serviteur v0.1.2

**Date:** 2026-12-08
**Change request:** Review-only; do not deploy, change production, install on the handset, expose credentials or alter Google billing or Firebase services.

## Evidence and scope

- Original Codex review with 10 findings: PR #2.
- Initial fixes: merged PR #3, Android v0.1.1.
- Codex second-pass review: PR #4, **4 residual findings** (3 P1, 1 P2).
- Corrective patch: merged PR #5, commit `3176a813bcbd43ffa322be2f90d4f2e9fd93ceed`, Android v0.1.2.
- Both gateway and Android jobs passed on the merged main GitHub Actions run `48002576897`; branch CI also passed `48002313928`.
- New ARM64 Android APK extracted and ZIP-verified. No physical handset validation yet.
- Cloudflare gateway source is unchanged by PR #5 (90 advertised MCP tools); previous verified deployment remains in place.
- Firebase project is used for FCM wake only. Neither Cloud Storage nor Firestore is required or has been enabled by this patch. Billing account status has not been independently confirmed.

## Required review checks — findings first

1. **P1 Vault truncation/data loss.** Inspect `VaultTools.kt` and `MainActivity.kt`. A blocking SAF provider may truncate on `openOutputStream(uri,"wt")` before returning the handle. Confirm that `destructiveWriteLock` serializes the entire destructive operation, including write verification and recovery, with both tree and writable revocation setters. Evaluate any remaining failure/partial-write cases, backup viability, provider timeouts, UI responsiveness, and cases where recovery itself fails. Reproduce with a slow/failing fake SAF provider; avoid simply asserting a lock exists.
2. **P1 Notification visibility.** Inspect `SessionService.kt`, FCM receiver, and posted main-thread tasks. Confirm notification checks occur *before* any command execution and inside asynchronous main-thread mutation paths. Explore notification revocation between a check and a mutation, long-running operations, and service start/stop transitions. Identify race windows and propose narrowly scoped fixes with tests.
3. **P1 Document disclosure after revoke.** Inspect `NativeTools.kt`, `SessionService.kt`, and local `MainActivity` share/clear callbacks. Evaluate URI+generation capture, the same-monitor boundary around `ws.send`, late clear/regrant, exception paths, `files_selected_read_text`, `files_selected_read_chunk`, `files_selected_metadata`, and any other document or vault read paths that could disclose data after revocation. Ensure an error reply cannot inadvertently include sensitive content.
4. **P2 Activity detection timestamp.** Confirm `ActivityHistory.accept` passes Google's detection time into `ContextStore.append`, that SQLite index `time_ms` uses the observation time, and that `recent`, `summary`, and retention interpret it correctly. Check correctness for delayed/out-of-order/bad timestamps and existing historical records. Verify code with a real SQLite test or runnable reproduction, not just text matching.
5. **Regression and release readiness.** Review the entire PR #5 diff (not only this audit Markdown), particularly `gateway/test/codex-rereview-guards.test.mjs` and changed structural guards. Verify CI and Android ABI/version. Identify any missed implementation routes for all 90 tools. Distinguish source/static coverage from runtime handset and real FCM smoke-test status.

## Deliverables

- Severity-ranked new findings with precise paths/lines, observed reproduction or test and impact.
- A specific disposition of each of the four second-pass issues: resolved, still reproducible, or unverified.
- Whether Android v0.1.2 may proceed to a **controlled handset smoke test**, and separately whether it is **production-ready**.
- Minimal repair changes, if necessary. No modification of production resources, secrets, Google Cloud billing, Blaze plan or Firebase buckets.

**Please do not report success simply because CI and APK ZIP validation pass.**

# Final pre-installation review request — Android Serviteur 0.1.3

Date: 2026-12-08. **Review-only; no runtime code changes proposed by this branch.**

## Exact release under review
- `main` commit: `19910bd28caa3d0eab20229c4bc9ffca46e7d43f` (merged PR #7).
- GitHub Actions merged-main run `48009281421`, latest attempt: Android + gateway successful. A previous attempt failed on Maven Central HTTP 429 downloading JUnit; retry succeeded without modifying code.
- Build: v0.1.3, app id `org.serviteur.android`, ARM64 APK built as a debug candidate. No physical-handset installation/test has been performed.
- The independent Codex review in PR #7 marked the fix-branch commit `302e73dd6ac9714d26d785b7fbf44b525270b9cb` **no findings**, before merge.
- The gateway Cloudflare Worker was previously deployed and its tool registry contained 90 unique declarations. PR #7 changes Android/CI only, not gateway modules.

## Required independent inspection
**IMPORTANT: Review the full merged main source and the actual Android changes in PR #7, not merely this new Markdown-only PR diff.** Compare the fix-branch code with the release commit where material. Validate independently, do not infer correctness from passing CI or another Codex verdict.

1. **Owner vault revocation versus provider block (previous P1):** `VaultWriteCoordinator.kt`, `VaultTools.kt`, MainActivity's Clear shared vault, `SessionService.finishSession`. Confirm brief permission gate and slow I/O gate separation. Attempt blocking-provider and thrown-provider reproductions, check for deadlocks, ANR, any write after revocation, on-device rollback or lost content, creation/mkdir paths and read leaking after revoke. Confirm the JVM test actually tests the relevant concurrency condition.
2. **Notification visibility at actual browser dispatch (previous P1):** `SessionService.kt` and `BrowserActivity.kt`. Check queued click/fill actions, `pageCommand` callback immediately before `port.postMessage`, browser navigation and screenshots, Android notification permission/channel disabled during session, and timing races or bypasses.
3. **Prior P1 document/vault security:** Re-check `NativeTools.kt` selected-document URI/generation, `SessionService` final socket send, all read paths and revoked sharing on reconnect.
4. **Firebase wake and Google billing boundaries:** `WakeConfig.kt`, `gateway/src/fcm.ts`, gateway wake registration and forget race logic. FCM acceptance does not prove real delivery. There is no Firebase Cloud Storage/Firestore dependency or permission to enable Blaze billing.
5. **Tool and deployment parity:** advertised 90 gateway tools (86 Android and 4 cloud), argument validators and actual Android dispatch; verify no missing, unsupported or silent functionality. Distinguish static evidence from live environment checks.
6. **Test coverage and release criteria:** Evaluate the JVM concurrency regression, gateway behavior tests, CI settings and APK provenance. Flag meaningful untested Android/FCM operations or release-signing issues.

## Verdict requested

Provide findings **first**, with P0/P1/P2 severity, exact file:line, practical impact and reproducible evidence. Explicitly decide **(a)** ready for controlled Redmi handset smoke test and **(b)** production-ready; these verdicts may differ.

Do not merge, deploy, install, mutate billing, create paid Google resources, expose tokens, or silently repair production from this review.

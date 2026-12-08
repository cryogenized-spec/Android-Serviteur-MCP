import assert from "node:assert/strict";
import { test } from "node:test";
import { readFileSync } from "node:fs";

const java = filename => readFileSync(
  new URL("../../android/app/src/main/java/org/serviteur/android/" + filename, import.meta.url), "utf8"
);

test("revocation and destructive SAF write use one monitor; backup restoration cannot be cancelled mid-write", () => {
  const source = java("VaultTools.kt");
  assert.match(source, /private val coordinator = VaultWriteCoordinator\(\)/);
  assert.match(source, /coordinator\.revoke \{\s*tree = selectedTree\s*writable = selectedTree != null && allowWrites/);
  const write = source.slice(source.indexOf("private fun write("), source.indexOf("@Synchronized fun execute("));
  assert.match(source, /coordinator\.commit\(authorizeWrite\) \{ write\(entry\.uri, bytes, old\) \}/);
  const coordinator = java("VaultWriteCoordinator.kt");
  assert.match(coordinator, /private val permissionGate = Any\(\)/);
  assert.match(coordinator, /private val providerGate = Any\(\)/);
  assert.match(coordinator, /synchronized\(permissionGate\)/);
  assert.match(coordinator, /synchronized\(providerGate\)/);
  assert.match(coordinator, /synchronized\(permissionGate\) \{ authorize\(\) \}/);
  assert.match(write, /resolver\.openOutputStream\(uri, "wt"\)/);
  assert.match(write, /stream\.write\(bytes\)/);
  assert.match(write, /if \(previous != null\)[\s\S]*?stream\.write\(previous\)/);
  assert.doesNotMatch(write, /stream\.write\(bytes\)[\s\S]*?authorize\(\)/);
});

test("document grant is checked and held across the last socket enqueue", () => {
  const native = java("NativeTools.kt");
  const service = java("SessionService.kt");
  assert.match(native, /private val documentSendLock = Any\(\)/);
  assert.match(native, /@Volatile var selectedDocument: Uri\? = null\s*set\(value\) \{[\s\S]*?synchronized\(documentSendLock\)/);
  assert.match(native, /fun documentGrant\(\)/);
  assert.match(native, /fun sendWhileDocumentAuthorized\(grant: DocumentGrant, send: \(\) -> Unit\)/);
  assert.match(service, /val documentGrant = if \(selectedDocumentResult\) NativeTools\.documentGrant\(\) else null/);
  assert.match(service, /NativeTools\.sendWhileDocumentAuthorized\(grant\) \{\s*if \(socket === ws && active\) ws\.send\(encodedReply\)/);
  assert.match(service, /"Document sharing ended"\)\.toString\(\)/);
});

test("notification visibility is checked before commands and in posted tasks", () => {
  const service = java("SessionService.kt");
  const start = service.indexOf("override fun onMessage(");
  const command = service.slice(start, service.indexOf("override fun onClosing(", start));
  assert.ok(start >= 0);
  assert.match(command, /if \(!sessionNotificationAvailable\(\)\) \{[\s\S]*?return/);
  assert.match(command, /check\(sessionNotificationAvailable\(\)\) \{ "Visible session notification is required" \}/);
  assert.equal((command.match(/check\(active && socket === ws && sessionNotificationAvailable\(\)\)/g)||[]).length, 2);
  assert.ok(command.indexOf("if (!sessionNotificationAvailable())") < command.indexOf("val data = when (tool)"));
});

test("detected-at timestamp is indexed in SQLite; received-at remains separate metadata", () => {
  const activity = java("ActivityHistory.kt");
  const store = java("ContextStore.kt");
  assert.match(activity, /observedAtUnixMs", detectedAt/);
  assert.match(activity, /receivedAtUnixMs", now/);
  assert.match(activity, /detectedAt\) \}/);
  assert.match(store, /fun append\(kind: String, payload: JSONObject, observedAtMs: Long = System\.currentTimeMillis\(\)\)/);
  assert.match(store, /put\("time_ms", observedAtMs\)/);
  assert.match(store, /"time_ms >= \?"/);
  assert.match(store, /"time_ms < \?"/);
});

test("queued browser page commands recheck notification visibility inside main-thread callback", () => {
  const service = java("SessionService.kt");
  const browser = java("BrowserActivity.kt");
  assert.match(service, /fun notificationVisibilityAllowed\(context: Context\): Boolean/);
  assert.match(service, /private fun sessionNotificationAvailable\(\): Boolean = notificationVisibilityAllowed\(this\)/);
  const start = browser.indexOf("fun pageCommand(tool: String, args: JSONObject)");
  const end = browser.indexOf("private fun validUrl(", start);
  assert.ok(start >= 0 && end > start);
  const callback = browser.slice(start, end);
  const gate = callback.indexOf("SessionService.notificationVisibilityAllowed(browser)");
  const send = callback.indexOf("port.postMessage(message)");
  assert.ok(gate >= 0 && send > gate, "notification gate must execute in the queued UI callback before dispatch");
  assert.match(callback, /check\(SessionService.active && SessionService.notificationVisibilityAllowed\(browser\)\)/);
  assert.match(callback, /check\(SessionService.active && browser.hasWindowFocus\(\) && browser.pageSharing &&/);
  assert.equal((callback.match(/SessionService.notificationVisibilityAllowed\(browser\)/g)||[]).length, 2);
});

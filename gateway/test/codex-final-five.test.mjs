import assert from "node:assert/strict";
import { test } from "node:test";
import { readFileSync } from "node:fs";

const source = name => readFileSync(new URL("../../android/app/src/main/java/org/serviteur/android/" + name, import.meta.url), "utf8");

test("vault results are generation-gated at the final WebSocket enqueue", () => {
  const service = source("SessionService.kt");
  const vault = source("VaultTools.kt");
  const gate = source("VaultWriteCoordinator.kt");
  assert.match(service, /val selectedVaultResult = tool in VaultTools\.names && tool != "vault_status"/);
  assert.match(service, /val vaultGrant = if \(selectedVaultResult\) VaultTools\.vaultGrant\(\) else null/);
  assert.match(service, /vaultTools\.execute\(tool, args, vaultGrant\)/);
  assert.match(vault, /val \(sharedTree, epoch\) = grant/);
  assert.match(service, /VaultTools\.sendWhileVaultAuthorized\(grant\) \{\s*if \(socket === ws && active\) ws\.send\(encodedReply\)/);
  assert.match(service, /"Vault sharing ended"/);
  assert.match(vault, /fun vaultGrant\(\): VaultGrant\?/);
  assert.match(vault, /fun sendWhileVaultAuthorized\(grant: VaultGrant, send: \(\) -> Unit\)/);
  assert.match(vault, /authorized\(epoch, sharedTree, false\)\s+return JSONObject\(\)\.put\("path", path\)\.put\("entries"/);
  assert.match(gate, /fun sendIfAuthorized\(epoch: Long, allowed: \(\) -> Boolean, send: \(\) -> Unit\): Boolean/);
  assert.match(gate, /synchronized\(permissionGate\) \{[\s\S]*?send\(\); true/);
});

test("Android 14+ dismissal invalidates actual session visibility, not just channel eligibility", () => {
  const s = source("SessionService.kt");
  assert.match(s, /fun notificationEligible\(context: Context\): Boolean/);
  assert.match(s, /fun notificationVisibilityAllowed\(context: Context\): Boolean/);
  assert.match(s, /manager\.activeNotifications\.any/);
  assert.match(s, /it\.id == NOTIFICATION_ID && it\.notification\.channelId == CHANNEL/);
  assert.match(s, /\.setDeleteIntent\(stop\)/);
  assert.match(s, /Notification\.FOREGROUND_SERVICE_IMMEDIATE/);
  assert.match(s, /notificationWatch = object : Runnable/);
  assert.match(s, /main\.postDelayed\(this, 1500L\)/);
  assert.match(s, /main\.removeCallbacks\(notificationWatch\)/);
  assert.match(s, /if \(!notificationEligible\(this\)\)/);
  assert.match(s, /if \(!sessionNotificationAvailable\(\)\) \{[\s\S]*?finishSession\("Session notification dismissed; disconnected"\)/);
});

test("a dismissed session notification is never reposted", () => {
  const s = source("SessionService.kt");
  assert.equal((s.match(/startForeground\(NOTIFICATION_ID/g) || []).length, 1);
  assert.doesNotMatch(s, /notifications\.notify\(NOTIFICATION_ID/);
});

test("late-denied browser commands do not poison pending-page state", () => {
  const s = source("BrowserActivity.kt");
  const start = s.indexOf("fun pageCommand(tool: String, args: JSONObject)");
  const end = s.indexOf("private fun validUrl(", start);
  assert.ok(start >= 0 && end > start);
  const body = s.slice(start, end);
  const finalCheck = body.lastIndexOf("SessionService.notificationVisibilityAllowed(browser)");
  const installPending = body.indexOf("browser.pendingPage = pending");
  const dispatch = body.indexOf("port.postMessage(message)");
  assert.ok(finalCheck >= 0 && finalCheck < installPending && installPending < dispatch);
  assert.match(body, /catch \(e: Exception\) \{\s*if \(browser\.pendingPage === pending\) browser\.pendingPage = null/);
});

test("Firebase SAF import does not read providers on Android main thread", () => {
  const s = source("MainActivity.kt");
  const start = s.indexOf("if (requestCode == IMPORT_FIREBASE_CONFIG)");
  const end = s.indexOf("if (requestCode == SCREEN_SHARE_REQUEST)", start);
  assert.ok(start >= 0 && end > start);
  const body = s.slice(start, end);
  assert.ok(body.indexOf("Thread {") < body.indexOf("openInputStream(uri)"));
  assert.ok(body.indexOf("openInputStream(uri)") < body.indexOf("runOnUiThread {"));
  assert.match(body, /WakeConfig\.configure\(appContext,/);
  assert.doesNotMatch(body, /\.readNBytes\(/);
  assert.match(body, /WakeConfig\.beginConfigImport\(\)/);
  const wake = source("WakeConfig.kt");
  assert.match(wake, /@Synchronized fun configure\([\s\S]*?check\(generation == configImportGeneration\.get\(\)\)[\s\S]*?\.putString\("firebase_options"/);
  assert.match(wake, /@Synchronized fun resetConfiguration\([\s\S]*?configImportGeneration\.incrementAndGet\(\)/);
  assert.match(s, /Thread \{\s*val outcome = runCatching \{ WakeConfig\.resetConfiguration\(appContext\) \}\s*runOnUiThread/);
});

test("actual activity history retention settings are reported", () => {
  const history = source("ActivityHistory.kt");
  const native = source("NativeTools.kt");
  const ui = source("MainActivity.kt");
  assert.match(history, /fun status\(context: Context\): JSONObject/);
  assert.match(history, /ContextStore\(context\)\.use \{ it\.retentionDays\(\) \}/);
  assert.doesNotMatch(history, /\.put\("retentionDays", 30\)/);
  assert.match(native, /"activity_status" -> ActivityHistory\.status\(context\)/);
  assert.match(ui, /ActivityHistory\.status\(applicationContext\)/);
});

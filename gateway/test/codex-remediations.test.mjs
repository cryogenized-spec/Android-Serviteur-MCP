import assert from "node:assert/strict";
import { test } from "node:test";
import { readFileSync } from "node:fs";

// Source-level guardrails complement (but do not replace) Android instrumentation
// and a real connected-handset integration test.
const src = path => readFileSync(new URL("../../" + path, import.meta.url), "utf8");

test("service validates notification visibility independent of MainActivity", () => {
  const code = src("android/app/src/main/java/org/serviteur/android/SessionService.kt");
  assert.match(code, /private fun sessionNotificationAvailable\(\)/);
  assert.match(code, /checkSelfPermission\(Manifest\.permission\.POST_NOTIFICATIONS\)/);
  assert.match(code, /manager\.areNotificationsEnabled\(\)/);
  assert.match(code, /manager\.getNotificationChannel\(CHANNEL\)\?\.importance/);
  assert.match(code, /if \(!sessionNotificationAvailable\(\)\) \{/);
  assert.match(code, /check\(sessionNotificationAvailable\(\)\)/);
});

test("selected document and vault refuse completion after revocation", () => {
  const native = src("android/app/src/main/java/org/serviteur/android/NativeTools.kt");
  assert.match(native, /documentGeneration\.incrementAndGet\(\)/);
  assert.match(native, /documentAuthorized\(uri, generation\)/);
  assert.match(native, /check\(documentAuthorized\(uri, generation\)\).*Document sharing ended/);
  const vault = src("android/app/src/main/java/org/serviteur/android/VaultTools.kt");
  assert.match(vault, /private val coordinator = VaultWriteCoordinator\(\)/);
  assert.match(vault, /coordinator\.revoke \{ field = value \}/);
  assert.match(vault, /private fun write\(uri: Uri, bytes: ByteArray, authorize: \(\) -> Unit, previous: ByteArray\? = null\)/);
  const coordinator = src("android/app/src/main/java/org/serviteur/android/VaultWriteCoordinator.kt");
  assert.match(coordinator, /synchronized\(providerGate\)/);
  assert.match(coordinator, /synchronized\(permissionGate\)/);
  assert.match(vault, /if \(previous != null\)/);
  assert.match(vault, /write\(entry\.uri, bytes, authorizeWrite, old\)/);
  assert.doesNotMatch(vault, /runCatching \{ authorizeWrite\(\); write\(entry\.uri, old, authorizeWrite\) \}/);
});

test("Firebase wake replay cache fails closed and config reset preserves unrelated data", () => {
  const wake = src("android/app/src/main/java/org/serviteur/android/WakeConfig.kt");
  assert.match(wake, /if \(retained\.length\(\) >= 256\) return/);
  assert.doesNotMatch(wake, /retained\.length\(\) < 63/);
  assert.match(wake, /fun resetConfiguration\(context: Context\)/);
  assert.match(wake, /check\(!prefs\(context\)\.getBoolean\("enabled", false\)\)/);
  assert.match(wake, /\.remove\("firebase_options"\)/);
  const activity = src("android/app/src/main/java/org/serviteur/android/MainActivity.kt");
  assert.match(activity, /Reset Firebase configuration/);
});

test("browser page bridge reconnects on URL changes without implicit re-sharing", () => {
  const page = src("android/app/src/main/assets/page-controls/page.js");
  assert.match(page, /function reconnect\(\)/);
  assert.match(page, /addEventListener\("hashchange", refreshUrl\)/);
  assert.match(page, /addEventListener\("popstate", refreshUrl\)/);
  assert.match(page, /setInterval\(refreshUrl, 400\)/);
  const browser = src("android/app/src/main/java/org/serviteur/android/BrowserActivity.kt");
  assert.match(browser, /if \(location != url\) revokePage\(\)/);
});

test("activity history preserves detection and reception timestamps", () => {
  const activity = src("android/app/src/main/java/org/serviteur/android/ActivityHistory.kt");
  assert.match(activity, /val detectedAt = result\.time/);
  assert.match(activity, /put\("observedAtUnixMs", detectedAt\)/);
  assert.match(activity, /put\("receivedAtUnixMs", now\)/);
  assert.match(activity, /classificationIsProbabilistic", true\), detectedAt\)/);
  const store = src("android/app/src/main/java/org/serviteur/android/ContextStore.kt");
  assert.match(store, /fun append\(kind: String, payload: JSONObject, observedAtMs: Long/);
  assert.match(store, /put\("time_ms", observedAtMs\)/);
});

test("gateway dispatch serializes device requests and blocks post-forget writes", () => {
  const gateway = src("gateway/src/index.ts");
  assert.match(gateway, /if \(!ws \|\| this\.pending\.size > 0\) return/);
  assert.match(gateway, /this\.queue\.push\(\{ tool, args, resolve, queuedAt: Date\.now\(\) \}\)/);
  assert.match(gateway, /Device request timed out/);
  assert.match(gateway, /server\.addEventListener\("close", \(\) => \{/);
  assert.match(gateway, /server\.close\(\)/);
  assert.match(gateway, /this\.ctx\.storage\.transaction\(async txn => \{/);
  assert.match(gateway, /if \(version !== startedAt\) return false/);
});

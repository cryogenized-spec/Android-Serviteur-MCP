import assert from "node:assert/strict";
import { test } from "node:test";
import { readFileSync } from "node:fs";

const src = file => readFileSync(new URL("../../android/app/src/main/java/org/serviteur/android/" + file, import.meta.url), "utf8");

test("socket never starts until the asynchronous FGS notification is observable", () => {
  const service = src("SessionService.kt");
  const start = service.slice(service.indexOf("override fun onStartCommand("), service.indexOf("private fun connectWhenNotificationPosted("));
  assert.ok(start.includes("startForeground(NOTIFICATION_ID, notification(sessionStatus))"));
  assert.ok(start.includes("notificationPublicationDeadlineMs = android.os.SystemClock.elapsedRealtime() + 5000L"));
  assert.ok(start.includes("connectWhenNotificationPosted(pairing)"));
  assert.ok(!start.includes("connectSocket(pairing)"), "Direct socket start would race system-server notification posting");
  const gate = service.slice(service.indexOf("private fun connectWhenNotificationPosted("), service.indexOf("private fun connectSocket("));
  assert.ok(gate.includes("if (!active || currentPairing !== pairing || socket != null) return"));
  assert.ok(gate.includes("if (!notificationEligible(this))"));
  assert.ok(gate.includes("if (sessionNotificationAvailable())"));
  assert.ok(gate.includes("connectSocket(pairing)"));
  assert.ok(gate.includes("main.postDelayed(notificationWatch, 1500L)"));
  assert.ok(gate.includes("android.os.SystemClock.elapsedRealtime() >= notificationPublicationDeadlineMs"));
  assert.ok(gate.includes("main.postDelayed(task, 125L)"));
  const auth = gate.indexOf("if (sessionNotificationAvailable())");
  assert.ok(auth < gate.indexOf("connectSocket(pairing)"));
  assert.ok(auth < gate.indexOf("main.postDelayed(notificationWatch, 1500L)"));
  assert.match(service, /notificationPoll\?\.let\(main::removeCallbacks\)/);
});

test("competing Firebase imports and resets serialize configuration mutations", () => {
  const wake = src("WakeConfig.kt");
  for (const name of ["init", "configure", "enable", "disable", "status", "resetConfiguration"]) {
    assert.match(wake, new RegExp("@Synchronized fun " + name + "\\(context: Context"));
  }
  const configure = wake.slice(wake.indexOf("fun configure(context:"), wake.indexOf("fun resetConfiguration(context:"));
  assert.ok(configure.indexOf('getString("firebase_options"') < configure.indexOf('putString("firebase_options"'));
  assert.ok(configure.includes("init(context)"));
  assert.match(wake, /if \(prefs\(context\)\.getBoolean\("enabled", false\)\)/);
  const activity = src("MainActivity.kt");
  const importStart = activity.indexOf("if (requestCode == IMPORT_FIREBASE_CONFIG)");
  const importEnd = activity.indexOf("if (requestCode == SCREEN_SHARE_REQUEST)",importStart);
  const work = activity.slice(importStart, importEnd);
  assert.ok(work.indexOf("Thread {") < work.indexOf("openInputStream(uri)"));
  assert.ok(work.indexOf("openInputStream(uri)") < work.indexOf("WakeConfig.configure(appContext"));
  assert.ok(work.indexOf("WakeConfig.configure(appContext") < work.indexOf("runOnUiThread"));
});

import assert from "node:assert/strict";
import {test} from "node:test";
import {readFileSync} from "node:fs";
import {nativeTools} from "../src/native-tool-schema.ts";
const read = path => readFileSync(new URL("../../android/" + path,import.meta.url),"utf8");
const manifest = read("app/src/main/AndroidManifest.xml");
const names = new Set(nativeTools.map(t=>t.name));

test("media projection requires the native foreground permission and user-consent entry",()=>{
  assert.match(manifest,/FOREGROUND_SERVICE_MEDIA_PROJECTION/);
  assert.match(manifest,/foregroundServiceType="mediaProjection"/);
  assert.match(manifest,/ScreenCaptureService/);
  assert.ok(names.has("screen_share_status"));
  assert.ok(names.has("screen_share_snapshot"));
  const source = read("app/src/main/java/org/serviteur/android/ScreenCaptureService.kt");
  assert.match(source,/getMediaProjection\(code, permission\)/);
  assert.match(source,/registerCallback/);
  assert.match(source,/setAction\(ACTION_STOP\)/);
});
test("accessibility control is Android-granted and locally enabled",()=>{
  assert.match(manifest,/BIND_ACCESSIBILITY_SERVICE/);
  const service = read("app/src/main/java/org/serviteur/android/ServiteurAccessibilityService.kt");
  assert.match(service,/SessionService\.active && enabled\(service\)/);
  assert.match(service,/isPassword/);
  assert.match(service,/setUserEnabled/);
  const xml = read("app/src/main/res/xml/serviteur_accessibility.xml");
  assert.match(xml,/canRetrieveWindowContent="true"/);
  assert.ok(names.has("screen_control_inspect"));
  assert.ok(names.has("screen_control_fill"));
});
test("activity recognition is opt-in, locally stored and bounded",()=>{
  assert.match(manifest,/ACTIVITY_RECOGNITION/);
  assert.match(read("app/src/main/java/org/serviteur/android/ActivityHistory.kt"),/requestActivityUpdates\(30_000L/);
  const store = read("app/src/main/java/org/serviteur/android/ContextStore.kt");
  assert.match(store,/retentionDays\(\)\.toLong\(\) \* 86400000/);
  assert.match(store,/days in 1\.\.365/);
  assert.match(store,/LIMIT 10000|LIMIT 10000|LIMIT 10000|ORDER BY id DESC LIMIT 10000/);
  assert.ok(names.has("history_clear"));
});
test("FCM wake requires explicit configuration, opt-in and authenticated messages",()=>{
  const source = read("app/src/main/java/org/serviteur/android/WakeConfig.kt");
  assert.match(source,/getBoolean\("enabled",false\)/);
  assert.match(source,/HmacSHA256/);
  assert.match(source,/MessageDigest\.isEqual/);
  assert.match(source,/RemoteMessage\.PRIORITY_HIGH/);
  assert.match(manifest,/ServiteurFirebaseService/);
  assert.ok(names.has("wake_registration_token"));
});

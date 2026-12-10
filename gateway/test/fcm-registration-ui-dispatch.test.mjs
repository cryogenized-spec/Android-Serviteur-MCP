import assert from "node:assert/strict";
import { test } from "node:test";
import { readFileSync } from "node:fs";

const android = file => readFileSync(new URL("../../android/app/src/main/java/org/serviteur/android/" + file, import.meta.url), "utf8");

test("wake registration runs on the UI dispatcher and retains owner visibility checks", () => {
  const service = android("SessionService.kt");
  const native = android("NativeTools.kt");
  assert.match(service, /in NativeTools\.names -> \{[\s\S]*?"wake_registration_token"\)\) \{\s*val task = FutureTask<JSONObject> \{\s*check\(active && socket === ws && sessionNotificationAvailable\(\)\)/);
  assert.match(native, /"wake_registration_token" -> \{ foreground\(\); JSONObject\(\)\.put\("token",WakeConfig\.registrationToken\(context\)\) \}/);
  assert.match(native, /activity\.hasWindowFocus\(\) && !context\.getSystemService\(KeyguardManager::class\.java\)\.isDeviceLocked/);
});

test("wake registration diagnostics use fixed reasons rather than arbitrary exception text", () => {
  const service = android("SessionService.kt");
  const gateway = readFileSync(new URL("../src/index.ts", import.meta.url), "utf8");
  for (const reason of ["wake_registration_activity_not_visible", "wake_registration_activity_not_focused_or_locked", "wake_registration_token_pending", "wake_registration_failed"]) {
    assert.ok(service.includes(reason));
    assert.ok(gateway.includes(reason));
  }
  assert.match(gateway, /knownReasons\.has\(failure\.error\)/);
  assert.match(gateway, /reason, deviceStatus: response\.status/);
});

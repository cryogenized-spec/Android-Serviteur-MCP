import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const file = p => readFileSync(new URL("../../" + p, import.meta.url), "utf8");

test("core build has no registered Android Accessibility service", () => {
  const gradle = file("android/app/build.gradle.kts");
  const manifest = file("android/app/src/core/AndroidManifest.xml");
  const main = file("android/app/src/main/AndroidManifest.xml");
  assert.match(gradle, /create\("core"\)/);
  assert.match(gradle, /create\("full"\)/);
  assert.match(manifest, /ServiteurAccessibilityService" tools:node="remove"/);
  assert.match(main, /android:label="@string\/serviteur_app_name"/);
  assert.match(gradle, /serviteur_app_name", "Android Serviteur Core"/);
  assert.match(gradle, /serviteur_app_name", "Android Serviteur"/);
});

test("Core clearly declares screen controls unavailable", () => {
  const accessibility = file("android/app/src/main/java/org/serviteur/android/ServiteurAccessibilityService.kt");
  const activity = file("android/app/src/main/java/org/serviteur/android/MainActivity.kt");
  assert.match(accessibility, /fun availableInBuild\(context: Context\): Boolean/);
  assert.match(accessibility, /\.put\("availableInBuild", availableInBuild\(context\)\)/);
  assert.match(accessibility, /check\(!on \|\| availableInBuild\(context\)\)/);
  assert.match(activity, /Core edition: cross-app screen inspection, clicking and typing are not included/);
  assert.match(activity, /if \(ServiteurAccessibilityService\.availableInBuild\(this\)\)/);
});

test("CI checks the final merged Core APK manifest, not just the source overlay", () => {
  const workflow = file(".github/workflows/ci.yml");
  assert.match(workflow, /gradle :app:assembleCoreDebug :app:assembleFullDebug/);
  assert.match(workflow, /aapt.*dump xmltree.*AndroidManifest.xml/);
  assert.match(workflow, /ServiteurAccessibilityService\|BIND_ACCESSIBILITY_SERVICE/);
  assert.match(workflow, /android-serviteur-core-arm64-debug/);
});

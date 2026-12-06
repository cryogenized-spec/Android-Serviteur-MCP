import assert from "node:assert/strict";
import { test } from "node:test";
import { validateArgs } from "../src/tool-arguments.ts";

test("read-only and navigation commands reject unexpected fields", () => {
  assert.equal(validateArgs("device_status", {}), true);
  assert.equal(validateArgs("browser_back", {}), true);
  for (const bad of [null, [], 1, "{}", { url: "https://example.org" }]) {
    assert.equal(validateArgs("browser_back", bad), false);
  }
});

test("browser navigation accepts HTTPS URLs and rejects unsafe or malformed input", () => {
  for (const url of ["https://example.org", "https://example.org/path?q=abc#section", "https://example.org:8443"]) {
    assert.equal(validateArgs("browser_navigate", { url }), true);
  }
  for (const url of ["http://example.org", "javascript:alert(1)", "file:///etc/passwd", "data:text/html,x", "https://user:pass@example.org", "not a URL", "", "https://example.org/" + "x".repeat(8192)]) {
    assert.equal(validateArgs("browser_navigate", { url }), false);
  }
  for (const args of [{}, { url: 42 }, { url: "https://example.org", unexpected: true }, null, []]) {
    assert.equal(validateArgs("browser_navigate", args), false);
  }
});

test("native tool inputs match declared parameter shapes", () => {
  assert.equal(validateArgs("app_open", {package:"com.example.app"}), true);
  assert.equal(validateArgs("app_open", {package:"com.example.app", command:"other"}), false);
  assert.equal(validateArgs("app_open", {package:"https://example.org"}), false);
  assert.equal(validateArgs("settings_open", {panel:"wifi"}), true);
  assert.equal(validateArgs("settings_open", {panel:"arbitrary"}), false);
  assert.equal(validateArgs("haptic_feedback", {durationMs:200}), true);
  for (const durationMs of [0, -1, 1001, 2.5, "200"]) assert.equal(validateArgs("haptic_feedback", {durationMs}), false);
  assert.equal(validateArgs("notification_post", {title:"Reminder", message:"Hello"}), true);
  assert.equal(validateArgs("notification_post", {title:" ", message:"Hello"}), false);
  assert.equal(validateArgs("notification_post", {title:"Hi", message:"x".repeat(501)}), false);
  assert.equal(validateArgs("location_get", {}), true);
  assert.equal(validateArgs("location_get", {background:true}), false);
  assert.equal(validateArgs("files_selected_read_text", {path:"/sdcard"}), false);
});

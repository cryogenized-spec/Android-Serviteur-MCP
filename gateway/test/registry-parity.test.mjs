import assert from "node:assert/strict";
import { test } from "node:test";
import { readFileSync } from "node:fs";
import { nativeTools } from "../src/native-tool-schema.ts";
import { validateArgs } from "../src/tool-arguments.ts";

const androidRoot = new URL("../../android/app/src/main/java/org/serviteur/android/", import.meta.url);
const readAndroid = name => readFileSync(new URL(name, androidRoot), "utf8");
const index = readFileSync(new URL("../src/index.ts", import.meta.url), "utf8");
const raw = index.slice(index.indexOf("const tools = [") + "const tools = ".length, index.indexOf("...nativeTools")).trim().replace(/,$/, "");
const gateway = [...JSON.parse(raw + "]"), ...nativeTools];
const session = readAndroid("SessionService.kt");
const names = source => [...source.matchAll(/"([a-z][a-z0-9_]+)"/g)].map(m => m[1]);
const core = names(session.match(/val names = JSONArray\(listOf\(([^)]*)\)/)?.[1] ?? "");
const modules = ["NativeTools.kt", "VaultTools.kt", "IncomingFiles.kt"].map(file => {
  const source = readAndroid(file);
  const declaration = source.match(/val names = listOf\(([\s\S]*?)\)/);
  assert.ok(declaration, file + ": missing tool declaration");
  return {file, keys:names(declaration[1]), handlers:source.slice(declaration.index + declaration[0].length)};
});
const android = [...core, ...modules.flatMap(m => m.keys)];

test("Android and gateway registries contain the same unique tool names", () => {
  const declared = gateway.map(t => t.name);
  assert.ok(declared.length >= 51);
  assert.equal(new Set(declared).size, declared.length, "Duplicate gateway names");
  assert.equal(new Set(android).size, android.length, "Duplicate Android names");
  assert.deepEqual([...declared].sort(), [...android].sort());
});

test("Every advertised tool has a dispatch reference and closed argument schema", () => {
  const dispatch = session.slice(session.indexOf("val data = when (tool)"), session.indexOf('reply.put("result", data)'));
  for (const key of core) assert.ok(dispatch.includes('"' + key + '"'), "Missing core dispatch: " + key);
  for (const m of modules) {
    assert.ok(dispatch.includes("in " + m.file.replace(".kt","") + ".names"), "Missing module dispatch: " + m.file);
    for (const key of m.keys) assert.ok(m.handlers.includes('"' + key + '"'), "Missing module dispatch reference: " + key);
  }
  for (const t of gateway) {
    assert.equal(t.inputSchema.type, "object", t.name);
    assert.equal(t.inputSchema.additionalProperties, false, t.name);
    assert.equal(typeof t.annotations.readOnlyHint, "boolean", t.name);
    const required = t.inputSchema.required ?? [];
    assert.equal(validateArgs(t.name, {}), required.length === 0, t.name + ": empty argument validation mismatch");
    assert.equal(validateArgs(t.name, {unexpected:true}), false, t.name + ": accepts unexpected argument");
    for (const key of required) assert.ok(Object.hasOwn(t.inputSchema.properties, key), t.name + ": required key missing in schema");
  }
});

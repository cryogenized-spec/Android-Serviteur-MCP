import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";

const source = readFileSync(new URL("../src/index.ts", import.meta.url), "utf8");
const js = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 }
}).outputText.replace(/^import .*;\s*$/gm, "")
  .replace("export default", "const defaultWorker =")
  .replace("export class DeviceSession", "class DeviceSession");

class FakeResponse {
  constructor(body, options = {}) {
    this.body = body;
    this.status = options.status || 200;
    this.ok = this.status >= 200 && this.status < 300;
    this.webSocket = options.webSocket;
  }
  static json(value, opts = {}) { return new FakeResponse(JSON.stringify(value), opts); }
  async json() { return JSON.parse(this.body); }
}
class FakeSocket {
  constructor() { this.listeners = new Map(); this.closed = false; this.sent = []; }
  accept() {}
  addEventListener(name, callback) {
    if (!this.listeners.has(name)) this.listeners.set(name, []);
    this.listeners.get(name).push(callback);
  }
  emit(name, event) { for (const cb of this.listeners.get(name) || []) cb(event); }
  send(message) {
    if (this.closed) throw new Error("socket closed");
    this.sent.push(message);
    this.peer.emit("message", { data: message });
  }
  close() { this.closed = true; }
}
function fakePair() {
  const client = new FakeSocket(), server = new FakeSocket();
  client.peer = server;
  server.peer = client;
  return { 0: client, 1: server };
}
class FakeDurableObject {
  constructor(ctx, env) { this.ctx = ctx; this.env = env; }
}
function setup() {
  const keyValues = new Map();
  const storage = {
    get: async key => keyValues.get(key),
    put: async (key, value) => { keyValues.set(key, value); },
    delete: async key => { keyValues.delete(key); },
    transaction: async callback => callback(storage)
  };
  const factory = new Function(
    "DurableObject", "nativeTools", "validateArgs", "sendFcmWake", "WebSocketPair", "Response",
    "Request", "crypto", "setTimeout", "clearTimeout", js + "\nreturn DeviceSession;"
  );
  const DeviceSession = factory(
    FakeDurableObject, [{ name: "wake_registration_token" }], () => true, () => { throw Error("No real FCM sends in tests"); },
    fakePair, FakeResponse, Request, globalThis.crypto, setTimeout, clearTimeout
  );
  const obj = new DeviceSession({ storage }, {});
  return { obj, storage };
}
const req = (path, opts = {}) => new Request("https://internal" + path, opts);
async function connect(obj) {
  const res = await obj.fetch(req("/device", { headers: { Upgrade: "websocket" } }));
  assert.equal(res.status, 101);
  return res.webSocket;
}
const run = (obj, tool = "device_status") => obj.fetch(req("/run", {
  method: "POST", body: JSON.stringify({ tool, arguments: {} })
}));
const tick = (ms = 10) => new Promise(resolve => setTimeout(resolve, ms));

test("DO sends one handset command at a time, not three simultaneous 8-second deadlines", async () => {
  const { obj } = setup();
  const client = await connect(obj);
  const queued = [];
  client.addEventListener("message", event => queued.push(JSON.parse(event.data)));
  const work = [run(obj), run(obj), run(obj)];
  await tick();
  assert.equal(queued.length, 1, "only one operation may reach serial Android dispatcher");
  client.send(JSON.stringify({ id: queued.shift().id, result: { success: true } }));
  await tick();
  assert.equal(queued.length, 1);
  client.send(JSON.stringify({ id: queued.shift().id, result: { success: true } }));
  await tick();
  assert.equal(queued.length, 1);
  client.send(JSON.stringify({ id: queued.shift().id, result: { success: true } }));
  for (const response of await Promise.all(work)) assert.equal(response.status, 200);
});

test("Forget wins over an older pending FCM registration", async () => {
  const { obj, storage } = setup();
  const client = await connect(obj);
  let request;
  client.addEventListener("message", event => { request = JSON.parse(event.data); });
  const registration = obj.fetch(req("/gateway-register", { method: "POST" }));
  await tick();
  assert.equal(request.tool, "wake_registration_token");
  const forgotten = await obj.fetch(req("/gateway-forget", { method: "POST" }));
  assert.equal((await forgotten.json()).wakeRegistered, false);
  client.send(JSON.stringify({ id: request.id, result: { token: "a".repeat(100) } }));
  const out = await registration;
  assert.equal(out.status, 409);
  assert.equal(await storage.get("fcmRegistrationToken"), undefined);
});

test("closing handshake calls server close and clears session", async () => {
  const { obj } = setup();
  const client = await connect(obj);
  const server = client.peer;
  assert.equal(server.closed, false);
  server.emit("close", { code: 1000 });
  assert.equal(server.closed, true);
  assert.equal(obj.socket, undefined);
});

import { nativeTools } from "./native-tool-schema";
import { validateArgs } from "./tool-arguments";
import { DurableObject } from "cloudflare:workers";
import { sendFcmWake } from "./fcm";

interface Env {
  DEVICE: DurableObjectNamespace<DeviceSession>;
  DEVICE_TOKEN: string;
  MCP_TOKEN: string;
  FIREBASE_PROJECT_ID?: string;
  FCM_SERVICE_ACCOUNT_JSON?: string;
}
const gatewayToolNames = new Set(["wake_gateway_register", "wake_gateway_status", "wake_gateway_forget", "wake_device"]);
const gatewayTools = [
  { name: "wake_gateway_register", description: "While the Android session is connected, privately register its enabled Firebase wake token with this gateway. The token is never returned.", inputSchema: { type: "object", properties: {}, additionalProperties: false }, annotations: { readOnlyHint: false, openWorldHint: false } },
  { name: "wake_gateway_status", description: "Read whether the gateway has a registered wake target and whether the Android session is connected. No secrets are returned.", inputSchema: { type: "object", properties: {}, additionalProperties: false }, annotations: { readOnlyHint: true, openWorldHint: false } },
  { name: "wake_gateway_forget", description: "Delete the registered Firebase wake destination from private gateway storage. Does not change Android settings.", inputSchema: { type: "object", properties: {}, additionalProperties: false }, annotations: { readOnlyHint: false, destructiveHint: true } },
  { name: "wake_device", description: "Request a signed, high-priority Firebase wake for the previously registered Android device; this does not confirm delivery or connection.", inputSchema: { type: "object", properties: {}, additionalProperties: false }, annotations: { readOnlyHint: false, openWorldHint: true } }
] as const;
const tools = [
  {
    "name": "device_status",
    "description": "Read model and Android version of the connected device.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "battery_status",
    "description": "Read battery percentage, charging state and temperature.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "network_status",
    "description": "Read active network transport, validation and metered status. Does not read traffic or credentials.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "storage_status",
    "description": "Read total and available bytes on the internal data volume.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "display_status",
    "description": "Read display dimensions, density and orientation.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "memory_status",
    "description": "Read total and available system memory, and low-memory state.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "device_capabilities",
    "description": "Discover Android API level and available hardware features, plus implemented session tools.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "sensors_list",
    "description": "List available physical sensors, units, hardware ranges and nominal power; no sensor samples collected.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "sensors_snapshot",
    "description": "Acquire one short foreground snapshot of available motion, rotation, light, proximity and environmental sensors. Returns sample age, units, accuracy and unavailable status.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "orientation_get",
    "description": "Read device pitch, roll, magnetic azimuth when available, and gravity-derived surface tilt. This measures device orientation, not human gaze; hold still for level readings.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true
    }
  },
  {
    "name": "browser_status",
    "description": "Read visible Serviteur browser page URL (without query or fragment), title, loading status and navigation availability.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": true,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_navigate",
    "description": "Navigate the user-opened Serviteur browser to an HTTPS URL; returns acceptance, not page-load completion.",
    "inputSchema": {
      "type": "object",
      "properties": {
        "url": {
          "type": "string",
          "minLength": 1,
          "maxLength": 8192,
          "format": "uri"
        }
      },
      "required": [
        "url"
      ],
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_back",
    "description": "Go back one page in the visible Serviteur browser.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_forward",
    "description": "Go forward one page in the visible Serviteur browser.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_reload",
    "description": "Reload the visible Serviteur browser page.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  {
    "name": "browser_stop",
    "description": "Stop loading the visible Serviteur browser page.",
    "inputSchema": {
      "type": "object",
      "properties": {},
      "additionalProperties": false
    },
    "annotations": {
      "readOnlyHint": false,
      "destructiveHint": false,
      "openWorldHint": true
    }
  },
  ...nativeTools,
  ...gatewayTools
];
const json = (value: unknown, status = 200) => Response.json(value, { status, headers: { "Cache-Control": "no-store" } });
function allowed(request: Request, secret: string | undefined) {
  return !!secret && secret.length >= 32 && request.headers.get("Authorization") === "Bearer " + secret;
}
export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const path = new URL(request.url).pathname;
    if (path === "/health" && request.method === "GET") return json({ ok: true });
    const device = env.DEVICE.get(env.DEVICE.idFromName("primary"));
    if (path === "/device") {
      if (!allowed(request, env.DEVICE_TOKEN)) return new Response("Unauthorized", { status: 401 });
      if (request.method !== "GET" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") return new Response("WebSocket required", { status: 426 });
      return device.fetch(request);
    }
    if (path !== "/mcp") return new Response("Not found", { status: 404 });
    if (!allowed(request, env.MCP_TOKEN)) return new Response("Unauthorized", { status: 401 });
    if (request.headers.has("Origin")) return new Response("Browser origins not enabled", { status: 403 });
    if (request.method !== "POST") return new Response("Method not allowed", { status: 405, headers: { Allow: "POST" } });
    let body: any;
    try { body = await request.json(); } catch { return json({ jsonrpc: "2.0", id: null, error: { code: -32700, message: "Parse error" } }, 400); }
    if (!body || body.jsonrpc !== "2.0" || typeof body.method !== "string") return json({ jsonrpc: "2.0", id: null, error: { code: -32600, message: "Invalid request" } }, 400);
    if (body.id === undefined) return new Response(null, { status: 202 });
    const result = (data: unknown) => json({ jsonrpc: "2.0", id: body.id, result: data });
    const error = (code: number, message: string) => json({ jsonrpc: "2.0", id: body.id, error: { code, message } });
    switch (body.method) {
      case "initialize": return result({ protocolVersion: ["2025-03-26", "2025-06-18", "2025-11-25"].includes(body.params?.protocolVersion) ? body.params.protocolVersion : "2025-06-18", capabilities: { tools: { listChanged: false } }, serverInfo: { name: "android-serviteur", version: "0.1.0" } });
      case "ping": return result({});
      case "tools/list": return result({ tools });
      case "tools/call": {
        const name = body.params?.name;
        if (!tools.some(t => t.name === name)) return error(-32602, "Unknown tool");
        const args = body.params?.arguments === undefined ? {} : body.params.arguments;
        if (gatewayToolNames.has(name) ? (args === null || typeof args !== "object" || Array.isArray(args) || Object.keys(args).length !== 0) : !validateArgs(name, args)) return error(-32602, "Invalid tool arguments");
        if (gatewayToolNames.has(name)) {
          try {
            if (name === "wake_device") {
              const saved = await device.fetch(new Request("https://internal/gateway-token"));
              if (!saved.ok) return result({ content: [{ type: "text", text: "No previously registered wake target" }], isError: true });
              const { token } = await saved.json() as { token: string };
              const delivery = await sendFcmWake(env, token);
              return result({ content: [{ type: "text", text: JSON.stringify({ ...delivery, deviceConnectionConfirmed: false }) }], isError: false });
            }
            const path = name === "wake_gateway_register" ? "/gateway-register" : name === "wake_gateway_forget" ? "/gateway-forget" : "/gateway-status";
            const response = await device.fetch(new Request("https://internal" + path, { method: name === "wake_gateway_status" ? "GET" : "POST" }));
            const value = await response.json();
            return result({ content: [{ type: "text", text: JSON.stringify(value) }], isError: !response.ok });
          } catch (e) {
            const message = e instanceof Error ? e.message : "Gateway wake operation failed";
            return result({ content: [{ type: "text", text: message }], isError: true });
          }
        }
        try {
          const data = await device.fetch(new Request("https://internal/run", { method: "POST", body: JSON.stringify({ tool: name, arguments: args }) }));
          const value = await data.json();
          if ((name === "browser_screenshot" || name === "screen_share_snapshot") && data.ok) {
            const image = value as {base64?: unknown; mimeType?: unknown; width?: unknown; height?: unknown};
            if (image.mimeType === "image/jpeg" && typeof image.base64 === "string" && image.base64.length <= 2000000 && /^[A-Za-z0-9+/]+={0,2}$/.test(image.base64)) {
              return result({ content: [{ type: "image", mimeType: image.mimeType, data: image.base64 }], isError: false });
            }
            return result({ content: [{type:"text",text:"Invalid screenshot response"}], isError:true });
          }
          return result({ content: [{ type: "text", text: JSON.stringify(value) }], isError: !data.ok });
        } catch { return result({ content: [{ type: "text", text: "Device unavailable" }], isError: true }); }
      }
      default: return error(-32601, "Method not found");
    }
  },
} satisfies ExportedHandler<Env>;

type Pending = { resolve: (response: Response) => void; timer: ReturnType<typeof setTimeout> };
type Queued = { tool: string; args: unknown; resolve: (response: Response) => void; queuedAt: number };
export class DeviceSession extends DurableObject<Env> {
  private socket?: WebSocket;
  private pending = new Map<string, Pending>();
  private queue: Queued[] = [];

  /** Android currently executes WebSocket commands serially; dispatch only one at a time. */
  private dispatchNext() {
    const ws = this.socket;
    if (!ws || this.pending.size > 0) return;
    while (this.queue.length) {
      const work = this.queue.shift()!;
      if (Date.now() - work.queuedAt > 30000) {
        work.resolve(json({ error: "Request expired before device dispatch" }, 504));
        continue;
      }
      const id = crypto.randomUUID();
      const timer = setTimeout(() => {
        if (!this.pending.has(id)) return;
        // A timed-out operation cannot be safely assumed cancelled on Android.
        // Terminate the session and do not dispatch any later queued mutations.
        try { ws.close(1011, "Device request timed out"); } catch {}
        this.endSession(ws, "Device response timed out", 504);
      }, 8000);
      this.pending.set(id, { resolve: work.resolve, timer });
      try { ws.send(JSON.stringify({ id, tool: work.tool, arguments: work.args })); }
      catch {
        try { ws.close(1011, "Dispatch failed"); } catch {}
        this.endSession(ws, "Device unavailable", 503);
      }
      return;
    }
  }

  private endSession(socket: WebSocket, message: string, status: number) {
    if (this.socket !== socket) return;
    this.socket = undefined;
    for (const p of this.pending.values()) {
      clearTimeout(p.timer);
      p.resolve(json({ error: message }, status));
    }
    this.pending.clear();
    for (const item of this.queue.splice(0)) item.resolve(json({ error: message }, status));
  }

  async fetch(request: Request): Promise<Response> {
    const path = new URL(request.url).pathname;
    if (path === "/device" && request.headers.get("Upgrade")?.toLowerCase() === "websocket") {
      if (this.socket) return new Response("Device session already connected", { status: 409 });
      const pair = new WebSocketPair();
      const client = pair[0], server = pair[1];
      server.accept();
      this.socket = server;
      server.addEventListener("message", event => {
        if (this.socket !== server || typeof event.data !== "string") return;
        try {
          const message = JSON.parse(event.data);
          const pending = this.pending.get(message.id);
          if (!pending || (!message.error && (!message.result || typeof message.result !== "object"))) return;
          clearTimeout(pending.timer);
          this.pending.delete(message.id);
          pending.resolve(message.error ? json({ error: String(message.error) }, 422) : json(message.result));
          this.dispatchNext();
        } catch { /* Ignore invalid replies. */ }
      });
      const disconnected = () => this.endSession(server, "Device disconnected", 503);
      server.addEventListener("close", () => {
        // Explicit close reply for compatibility_date 2025-06-01.
        try { server.close(); } catch {}
        disconnected();
      });
      server.addEventListener("error", () => {
        try { server.close(1011, "Transport error"); } catch {}
        disconnected();
      });
      return new Response(null, { status: 101, webSocket: client });
    }
    if (path === "/gateway-status" && request.method === "GET") {
      const registered = !!(await this.ctx.storage.get<string>("fcmRegistrationToken"));
      return json({ deviceConnected: !!this.socket, wakeRegistered: registered });
    }
    if (path === "/gateway-token" && request.method === "GET") {
      const token = await this.ctx.storage.get<string>("fcmRegistrationToken");
      return token ? json({ token }) : json({ error: "Not registered" }, 404);
    }
    if (path === "/gateway-forget" && request.method === "POST") {
      await this.ctx.storage.transaction(async txn => {
        const version = (await txn.get<number>("fcmGeneration")) ?? 0;
        await txn.put("fcmGeneration", version + 1);
        await txn.delete("fcmRegistrationToken");
      });
      return json({ wakeRegistered: false });
    }
    if (path === "/gateway-register" && request.method === "POST") {
      if (!this.socket) return json({ error: "Device must first connect and enable FCM" }, 503);
      const startedAt = (await this.ctx.storage.get<number>("fcmGeneration")) ?? 0;
      const response = await this.fetch(new Request("https://internal/run", {
        method: "POST", body: JSON.stringify({ tool: "wake_registration_token", arguments: {} })
      }));
      if (!response.ok) {
        const failure = await response.json().catch(() => ({})) as { error?: unknown };
        const knownReasons = new Set([
          "wake_registration_activity_not_visible",
          "wake_registration_activity_not_focused_or_locked",
          "wake_registration_token_pending",
          "wake_registration_failed",
        ]);
        const reason = typeof failure.error === "string" && knownReasons.has(failure.error)
          ? failure.error : "wake_registration_device_request_failed";
        return json({ error: "Could not retrieve device registration", reason, deviceStatus: response.status }, 503);
      }
      const payload = await response.json() as { token?: unknown };
      if (typeof payload.token !== "string" || payload.token.length < 50 || payload.token.length > 4096) {
        return json({ error: "FCM wake not yet registered in Android" }, 422);
      }
      const registered = await this.ctx.storage.transaction(async txn => {
        const version = (await txn.get<number>("fcmGeneration")) ?? 0;
        if (version !== startedAt) return false;
        await txn.put("fcmRegistrationToken", payload.token);
        return true;
      });
      return registered ? json({ wakeRegistered: true }) :
        json({ error: "Registration cancelled by a later Forget request" }, 409);
    }
    if (path !== "/run" || request.method !== "POST") return new Response("Not found", { status: 404 });
    const { tool, arguments: args } = await request.json() as { tool: string; arguments: unknown };
    if (!tools.some(t => t.name === tool)) return json({ error: "Unknown tool" }, 400);
    if (!validateArgs(tool, args)) return json({ error: "Invalid arguments" }, 400);
    const ws = this.socket;
    if (!ws) return json({ error: "Device is offline; open Android Serviteur and connect." }, 503);
    if (this.queue.length >= 32) return json({ error: "Device queue full; retry when current requests finish" }, 503);
    return new Promise<Response>(resolve => {
      this.queue.push({ tool, args, resolve, queuedAt: Date.now() });
      this.dispatchNext();
    });
  }
}

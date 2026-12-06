import { nativeTools } from "./native-tool-schema";
import { validateArgs } from "./tool-arguments";
import { DurableObject } from "cloudflare:workers";

interface Env { DEVICE: DurableObjectNamespace<DeviceSession>; DEVICE_TOKEN: string; MCP_TOKEN: string }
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
  ...nativeTools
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
        if (!validateArgs(name, args)) return error(-32602, "Invalid tool arguments");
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
export class DeviceSession extends DurableObject<Env> {
  private socket?: WebSocket;
  private pending = new Map<string, Pending>();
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
        } catch { /* Ignore invalid replies. */ }
      });
      const disconnected = () => {
        if (this.socket !== server) return;
        this.socket = undefined;
        for (const p of this.pending.values()) { clearTimeout(p.timer); p.resolve(json({ error: "Device disconnected" }, 503)); }
        this.pending.clear();
      };
      server.addEventListener("close", disconnected);
      server.addEventListener("error", disconnected);
      return new Response(null, { status: 101, webSocket: client });
    }
    if (path !== "/run" || request.method !== "POST") return new Response("Not found", { status: 404 });
    const { tool, arguments: args } = await request.json() as { tool: string; arguments: unknown };
    if (!tools.some(t => t.name === tool)) return json({ error: "Unknown tool" }, 400);
    if (!validateArgs(tool, args)) return json({ error: "Invalid arguments" }, 400);
    const ws = this.socket;
    if (!ws) return json({ error: "Device is offline; open Android Serviteur and connect." }, 503);
    return new Promise<Response>(resolve => {
      const id = crypto.randomUUID();
      const timer = setTimeout(() => { this.pending.delete(id); resolve(json({ error: "Device response timeout" }, 504)); }, 8000);
      this.pending.set(id, { resolve, timer });
      try { ws.send(JSON.stringify({ id, tool, arguments: args })); }
      catch { clearTimeout(timer); this.pending.delete(id); resolve(json({ error: "Device unavailable" }, 503)); }
    });
  }
}

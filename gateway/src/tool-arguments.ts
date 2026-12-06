export function validateArgs(tool: string, args: unknown): args is Record<string, unknown> {
  if (!args || typeof args !== "object" || Array.isArray(args)) return false;
  const a = args as Record<string, unknown>;
  const keys = Object.keys(a);
  const only = (...expected: string[]) => keys.length === expected.length && expected.every(k => Object.prototype.hasOwnProperty.call(a, k));
  const string = (v: unknown, limit: number): v is string => typeof v === "string" && v.trim().length > 0 && v.length <= limit;
  const vaultPath = (v: unknown, allowEmpty = false): v is string => typeof v === "string" && v.length <= 1024 && ((allowEmpty && v === "") || (v.split("/").length <= 32 && v.split("/").every(part => part.trim().length > 0 && part.length <= 255 && !part.startsWith(".") && !part.includes("\\") && ![...part].some(c => c.charCodeAt(0) < 32))));
  const markdownPath = (v: unknown): v is string => vaultPath(v) && v.toLowerCase().endsWith(".md");
  const noteText = (v: unknown): v is string => typeof v === "string" && new TextEncoder().encode(v).length <= 65536;
  const transferId = (v: unknown): v is string => typeof v === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(v);
  const transferOffset = (v: unknown): v is number => typeof v === "number" && Number.isInteger(v) && v >= 0 && v <= 134217728;
  const sensorKeys = ["accelerometer","linearAcceleration","gravity","gyroscope","magneticField","rotationVector","gameRotationVector","light","proximity","pressure","ambientTemperature","relativeHumidity"];
  const knownSensor = (v: unknown): v is string => typeof v === "string" && sensorKeys.includes(v);
  const integerIn = (v: unknown, lo: number, hi: number): v is number => typeof v === "number" && Number.isInteger(v) && v >= lo && v <= hi;
  const pageGeneration = (v: unknown): v is string => typeof v === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(v);
  const pageElement = (v: unknown): v is string => typeof v === "string" && /^[1-9][0-9]{0,2}$/.test(v);
  const phoneNumber = (v: unknown): v is string => typeof v === "string" && v.length >= 1 && v.length <= 32 && /^[+0-9() .-]+$/.test(v);
  const elementId = (v: unknown): v is string => typeof v === "string" && /^[1-9][0-9]{0,2}$/.test(v);
  const generationId = (v: unknown): v is string => typeof v === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(v);
  switch (tool) {
    case "history_mark": return only("label","note") && string(a.label,80) && typeof a.note === "string" && a.note.length <= 1024;
    case "history_set_retention": return only("days") && integerIn(a.days,1,365);
    case "screen_control_click": return only("generation","elementId") && generationId(a.generation) && elementId(a.elementId);
    case "screen_control_fill": return only("generation","elementId","text") && generationId(a.generation) && elementId(a.elementId) && typeof a.text === "string" && a.text.length <= 4096;
    case "screen_control_scroll": return only("generation","elementId","direction") && generationId(a.generation) && elementId(a.elementId) && (a.direction === "forward" || a.direction === "backward");
    case "app_dial": return only("number") && phoneNumber(a.number);
    case "app_sms_draft": return only("number","text") && phoneNumber(a.number) && typeof a.text === "string" && a.text.length <= 2000;
    case "app_open_map": return only("latitude","longitude") && typeof a.latitude === "number" && Number.isFinite(a.latitude) && a.latitude >= -90 && a.latitude <= 90 && typeof a.longitude === "number" && Number.isFinite(a.longitude) && a.longitude >= -180 && a.longitude <= 180;
    case "browser_tab_select":
    case "browser_tab_close": return only("index") && integerIn(a.index,0,999);
    case "history_get": return only("sinceUnixMs","limit") && integerIn(a.sinceUnixMs,0,9999999999999) && integerIn(a.limit,1,200);
    case "history_summary": return only("sinceUnixMs") && integerIn(a.sinceUnixMs,0,9999999999999);
    case "app_share_text": return only("text") && string(a.text,16384);
    case "app_compose_email": return only("recipient","subject","body") && string(a.recipient,254) && /^[^\s@,;?&#]+@[^\s@,;?&#]+$/.test(a.recipient) && typeof a.subject === "string" && a.subject.length <= 200 && !/[\r\n]/.test(a.subject) && typeof a.body === "string" && a.body.length <= 16384;
    case "app_view_url": {
      if (!only("url") || !string(a.url,8192)) return false;
      try { const url = new URL(a.url); return url.protocol === "https:" && !!url.hostname && !url.username && !url.password; } catch { return false; }
    }
    case "browser_click": return only("generation","elementId") && pageGeneration(a.generation) && pageElement(a.elementId);
    case "browser_fill": return only("generation","elementId","text") && pageGeneration(a.generation) && pageElement(a.elementId) && typeof a.text === "string" && a.text.length <= 4096;
    case "location_refresh": return only("provider") && typeof a.provider === "string" && ["automatic","gps","network"].includes(a.provider);
    case "sensor_read": return only("sensor") && knownSensor(a.sensor);
    case "sensor_sample": return only("sensor","durationMs","rateHz") && knownSensor(a.sensor) && integerIn(a.durationMs,100,3000) && integerIn(a.rateHz,1,50);
    case "browser_scroll": return only("x", "y") && typeof a.x === "number" && Number.isFinite(a.x) && a.x >= -3 && a.x <= 3 && typeof a.y === "number" && Number.isFinite(a.y) && a.y >= -3 && a.y <= 3;
    case "file_receive_begin": return only("name","mimeType","totalBytes","sha256") && string(a.name,255) && a.name !== "." && a.name !== ".." && !/[\/\\\x00-\x1f]/.test(a.name) && string(a.mimeType,127) && /^[A-Za-z0-9!#$&^_.+-]+\/[A-Za-z0-9!#$&^_.+-]+$/.test(a.mimeType) && transferOffset(a.totalBytes) && typeof a.sha256 === "string" && /^[a-f0-9]{64}$/.test(a.sha256);
    case "file_receive_chunk": return only("transferId", "offset", "base64") && transferId(a.transferId) && transferOffset(a.offset) && typeof a.base64 === "string" && a.base64.length >= 4 && a.base64.length <= 87384 && a.base64.length % 4 === 0 && /^[A-Za-z0-9+/]+={0,2}$/.test(a.base64) && (a.base64.length / 4 * 3 - (a.base64.endsWith("==") ? 2 : a.base64.endsWith("=") ? 1 : 0)) <= 65536;
    case "file_receive_finish":
    case "file_receive_cancel": return only("transferId") && transferId(a.transferId);
    case "files_selected_read_chunk": return only("offset", "length") && typeof a.offset === "number" && Number.isInteger(a.offset) && a.offset >= 0 && a.offset <= 1073741824 && typeof a.length === "number" && Number.isInteger(a.length) && a.length >= 1 && a.length <= 65536;
    case "vault_list": return only("path") && vaultPath(a.path, true);
    case "vault_read": return only("path") && markdownPath(a.path);
    case "vault_mkdir": return only("path") && vaultPath(a.path);
    case "vault_create": return only("path", "text") && markdownPath(a.path) && noteText(a.text);
    case "vault_update": return only("path", "text", "expectedSha256") && markdownPath(a.path) && noteText(a.text) && typeof a.expectedSha256 === "string" && /^[a-f0-9]{64}$/.test(a.expectedSha256);
    case "app_open":
      return only("package") && string(a.package, 255) && /^[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)*$/.test(a.package);
    case "settings_open":
      return only("panel") && typeof a.panel === "string" && ["wifi", "bluetooth", "network", "display", "sound", "location", "battery", "serviteur"].includes(a.panel);
    case "haptic_feedback":
      return only("durationMs") && typeof a.durationMs === "number" && Number.isInteger(a.durationMs) && a.durationMs >= 1 && a.durationMs <= 1000;
    case "notification_post":
      return only("title", "message") && string(a.title, 100) && string(a.message, 500);
  }
  if (tool !== "browser_navigate") return keys.length === 0;
  if (Object.keys(a).length !== 1 || typeof a.url !== "string" || a.url.length > 8192) return false;
  try { const url = new URL(a.url); return url.protocol === "https:" && !!url.hostname && !url.username && !url.password; }
  catch { return false; }
}

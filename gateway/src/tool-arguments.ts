export function validateArgs(tool: string, args: unknown): args is Record<string, unknown> {
  if (!args || typeof args !== "object" || Array.isArray(args)) return false;
  const a = args as Record<string, unknown>;
  const keys = Object.keys(a);
  const only = (...expected: string[]) => keys.length === expected.length && expected.every(k => Object.prototype.hasOwnProperty.call(a, k));
  const string = (v: unknown, limit: number): v is string => typeof v === "string" && v.trim().length > 0 && v.length <= limit;
  const vaultPath = (v: unknown, allowEmpty = false): v is string => typeof v === "string" && v.length <= 1024 && ((allowEmpty && v === "") || (v.split("/").length <= 32 && v.split("/").every(part => part.trim().length > 0 && part.length <= 255 && !part.startsWith(".") && !part.includes("\\") && ![...part].some(c => c.charCodeAt(0) < 32))));
  const markdownPath = (v: unknown): v is string => vaultPath(v) && v.toLowerCase().endsWith(".md");
  const noteText = (v: unknown): v is string => typeof v === "string" && new TextEncoder().encode(v).length <= 65536;
  switch (tool) {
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

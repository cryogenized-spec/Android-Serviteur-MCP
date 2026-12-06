export function validateArgs(tool: string, args: unknown): args is Record<string, unknown> {
  if (!args || typeof args !== "object" || Array.isArray(args)) return false;
  const a = args as Record<string, unknown>;
  const keys = Object.keys(a);
  const only = (...expected: string[]) => keys.length === expected.length && expected.every(k => Object.prototype.hasOwnProperty.call(a, k));
  const string = (v: unknown, limit: number): v is string => typeof v === "string" && v.trim().length > 0 && v.length <= limit;
  switch (tool) {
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

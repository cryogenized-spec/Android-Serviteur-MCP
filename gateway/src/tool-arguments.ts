export function validateArgs(tool: string, args: unknown): args is Record<string, unknown> {
  if (!args || typeof args !== "object" || Array.isArray(args)) return false;
  const a = args as Record<string, unknown>;
  if (tool !== "browser_navigate") return Object.keys(a).length === 0;
  if (Object.keys(a).length !== 1 || typeof a.url !== "string" || a.url.length > 8192) return false;
  try { const url = new URL(a.url); return url.protocol === "https:" && !!url.hostname && !url.username && !url.password; }
  catch { return false; }
}

/**
 * Where to send the user after signing in. Only same-origin paths are
 * accepted, so a crafted ?next= link cannot redirect to another site.
 */
export function safeNextPath(search: string, fallback = "/dashboard"): string {
  const next = new URLSearchParams(search).get("next");
  if (!next || !next.startsWith("/") || next.startsWith("//") || next.includes("\\")) {
    return fallback;
  }
  return next;
}

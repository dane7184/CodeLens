interface Settings {
  theme: string;
  pageSize: number;
}

function isSettings(value: unknown): value is Settings {
  if (typeof value !== "object" || value === null) {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return typeof candidate.theme === "string" && typeof candidate.pageSize === "number";
}

export function parseSettings(raw: string): Settings {
  const settings: unknown = JSON.parse(raw);
  if (!isSettings(settings)) {
    throw new Error("Invalid settings");
  }
  return settings;
}

export function pageCount(total: number, raw: string): number {
  return Math.ceil(total / parseSettings(raw).pageSize);
}

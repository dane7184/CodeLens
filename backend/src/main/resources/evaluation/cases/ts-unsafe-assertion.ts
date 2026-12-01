interface Settings {
  theme: string;
  pageSize: number;
}

export function parseSettings(raw: string): Settings {
  const settings = JSON.parse(raw) as Settings;
  return settings;
}

export function pageCount(total: number, raw: string): number {
  return Math.ceil(total / parseSettings(raw).pageSize);
}

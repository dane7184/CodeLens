export const LANGUAGES = ["JAVA", "JAVASCRIPT", "TYPESCRIPT", "PYTHON", "SQL"] as const;
export type Language = (typeof LANGUAGES)[number];

export const ANALYSIS_MODES = ["EXPLAIN", "BUGS", "SECURITY", "FULL"] as const;
export type AnalysisMode = (typeof ANALYSIS_MODES)[number];

export const ANALYSIS_DEPTHS = ["QUICK", "STANDARD", "DEEP"] as const;
export type AnalysisDepth = (typeof ANALYSIS_DEPTHS)[number];

export const SEVERITIES = ["CRITICAL", "HIGH", "MEDIUM", "LOW", "INFO"] as const;
export type Severity = (typeof SEVERITIES)[number];

export const CATEGORIES = [
  "BUG",
  "SECURITY",
  "PERFORMANCE",
  "LOGIC",
  "RESOURCE_MANAGEMENT",
  "ASYNC",
  "TYPE_SAFETY",
  "CODE_QUALITY",
] as const;
export type Category = (typeof CATEGORIES)[number];

export const SOURCE_TYPES = ["AI", "STATIC", "MERGED"] as const;
export type SourceType = (typeof SOURCE_TYPES)[number];

export const LANGUAGE_META: Record<
  Language,
  { label: string; monaco: string; extensions: string[] }
> = {
  JAVA: { label: "Java", monaco: "java", extensions: [".java"] },
  JAVASCRIPT: {
    label: "JavaScript",
    monaco: "javascript",
    extensions: [".js", ".jsx", ".mjs", ".cjs"],
  },
  TYPESCRIPT: {
    label: "TypeScript",
    monaco: "typescript",
    extensions: [".ts", ".tsx", ".mts", ".cts"],
  },
  PYTHON: { label: "Python", monaco: "python", extensions: [".py"] },
  SQL: { label: "SQL", monaco: "sql", extensions: [".sql"] },
};

export const MODE_META: Record<AnalysisMode, { label: string; description: string }> = {
  EXPLAIN: {
    label: "Explain code",
    description: "Purpose, execution flow and key components. No issue hunting.",
  },
  BUGS: {
    label: "Detect bugs",
    description: "Logic errors, null handling, boundaries, async and resource issues.",
  },
  SECURITY: {
    label: "Security review",
    description: "Injection, secrets, unsafe APIs and other vulnerabilities.",
  },
  FULL: {
    label: "Full analysis",
    description: "Explanation, bugs and security findings together.",
  },
};

export const DEPTH_META: Record<AnalysisDepth, { label: string; description: string }> = {
  QUICK: { label: "Quick", description: "Fastest. Highest-signal findings only." },
  STANDARD: { label: "Standard", description: "Balanced coverage and speed." },
  DEEP: { label: "Deep", description: "Most thorough. Slower and uses more tokens." },
};

export const CATEGORY_LABELS: Record<Category, string> = {
  BUG: "Bug",
  SECURITY: "Security",
  PERFORMANCE: "Performance",
  LOGIC: "Logic",
  RESOURCE_MANAGEMENT: "Resource management",
  ASYNC: "Async",
  TYPE_SAFETY: "Type safety",
  CODE_QUALITY: "Code quality",
};

export const SEVERITY_LABELS: Record<Severity, string> = {
  CRITICAL: "Critical",
  HIGH: "High",
  MEDIUM: "Medium",
  LOW: "Low",
  INFO: "Info",
};

/** Must match codelens.analysis.max-source-chars on the backend. */
export const MAX_SOURCE_CHARS = 50_000;
export const MAX_UPLOAD_BYTES = 200 * 1024;

export const API_BASE_URL =
  process.env.NEXT_PUBLIC_API_URL?.replace(/\/$/, "") ?? "http://localhost:8080";

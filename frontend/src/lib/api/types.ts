import type {
  AnalysisDepth,
  AnalysisMode,
  Category,
  Language,
  Severity,
  SourceType,
} from "@/lib/constants";

export type AnalysisStatus = "PENDING" | "RUNNING" | "COMPLETED" | "FAILED";
export type AnalysisStage =
  | "QUEUED"
  | "VALIDATING"
  | "STATIC_ANALYSIS"
  | "AI_ANALYSIS"
  | "MERGING"
  | "DONE";

export type SeverityCounts = Record<Severity, number>;

export interface Issue {
  id: string;
  title: string;
  category: Category;
  severity: Severity;
  /** Null for rule-based findings, which carry no model confidence. */
  confidence: number | null;
  /** Null when the location could not be established. */
  startLine: number | null;
  endLine: number | null;
  description: string;
  rootCause: string | null;
  impact: string | null;
  suggestedFix: string | null;
  correctedCode: string | null;
  sourceType: SourceType;
  tool: string | null;
  ruleId: string | null;
}

export interface Explanation {
  purpose: string | null;
  executionFlow: { step: number; description: string }[];
  components: { name: string; description: string }[];
  recommendations: string[];
  warnings: string[];
}

export interface AnalysisDetail {
  id: string;
  title: string;
  language: Language;
  mode: AnalysisMode;
  depth: AnalysisDepth;
  status: AnalysisStatus;
  stage: AnalysisStage;
  sourceCode: string;
  summary: string | null;
  explanation: Explanation;
  issues: Issue[];
  severityCounts: SeverityCounts;
  correctedCode: string | null;
  llmProvider: string | null;
  llmModel: string | null;
  demoProvider: boolean;
  staticTools: string[];
  errorMessage: string | null;
  createdAt: string;
  completedAt: string | null;
}

export interface AnalysisSummary {
  id: string;
  title: string;
  language: Language;
  mode: AnalysisMode;
  status: AnalysisStatus;
  summary: string | null;
  issueCount: number;
  severityCounts: SeverityCounts;
  createdAt: string;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface AnalysisStats {
  totalAnalyses: number;
  totalIssues: number;
  criticalIssues: number;
  highIssues: number;
  severityCounts: SeverityCounts;
  languages: { language: Language; count: number }[];
  activity: { date: string; count: number }[];
}

export interface Health {
  status: "UP" | "DEGRADED";
  database: "UP" | "DOWN";
  version: string;
  llm: { provider: string; model: string; demo: boolean };
  staticAnalyzers: string[];
  time: string;
}

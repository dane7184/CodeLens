import { apiRequest } from "@/lib/api/client";
import type { Category, Language, Severity, SourceType } from "@/lib/constants";

export type RunStatus = "RUNNING" | "COMPLETED" | "FAILED";
export type CaseOutcome = "DETECTED" | "MISSED" | "ERROR";
export type FindingClassification =
  | "MATCH"
  | "DUPLICATE"
  | "INFORMATIONAL"
  | "TOLERATED"
  | "FALSE_POSITIVE";

export interface EvaluationDataset {
  id: string;
  title: string;
  language: Language;
  category: Category;
  severity: Severity;
  sourceCode: string;
  expectedIssue: string;
  expectedStartLine: number;
  expectedEndLine: number;
  correctedReferenceCode: string;
  expectedDetected: boolean;
}

export interface ReportedFinding {
  title: string;
  category: Category;
  severity: Severity;
  startLine: number | null;
  endLine: number | null;
  sourceType: SourceType;
  classification: FindingClassification;
}

export interface CaseResult {
  datasetId: string;
  title: string;
  language: Language;
  category: Category;
  severity: Severity;
  expectedStartLine: number;
  expectedEndLine: number;
  expectedIssue: string;
  outcome: CaseOutcome;
  reportedIssues: number;
  falsePositives: number;
  matchedTitle: string | null;
  matchedStartLine: number | null;
  matchedEndLine: number | null;
  matchedSource: SourceType | null;
  /** Null when the issue was not detected, so no fix could be checked. */
  fixValidated: boolean | null;
  fixNote: string | null;
  findings: ReportedFinding[];
  errorMessage: string | null;
  durationMs: number;
}

export interface EvaluationRun {
  id: string;
  status: RunStatus;
  totalCases: number;
  completedCases: number;
  truePositives: number;
  falsePositives: number;
  falseNegatives: number;
  /** Ratios are null when their denominator is zero. */
  detectionRate: number | null;
  precision: number | null;
  f1Score: number | null;
  fixesAttempted: number;
  fixesValidated: number;
  fixValidationRate: number | null;
  llmProvider: string | null;
  llmModel: string | null;
  demoProvider: boolean;
  staticTools: string[];
  errorMessage: string | null;
  createdAt: string;
  completedAt: string | null;
  /** Present only when a single run is requested. */
  cases: CaseResult[] | null;
}

export const evaluationsApi = {
  datasets: (signal?: AbortSignal) =>
    apiRequest<EvaluationDataset[]>("/evaluations/datasets", { signal }),
  start: () => apiRequest<EvaluationRun>("/evaluations/run", { method: "POST" }),
  runs: (signal?: AbortSignal) => apiRequest<EvaluationRun[]>("/evaluations/runs", { signal }),
  run: (id: string, signal?: AbortSignal) =>
    apiRequest<EvaluationRun>(`/evaluations/runs/${encodeURIComponent(id)}`, { signal }),
};

export const evaluationKeys = {
  datasets: ["evaluation-datasets"] as const,
  runs: ["evaluation-runs"] as const,
  run: (id: string) => ["evaluation-run", id] as const,
};

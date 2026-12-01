import { apiRequest } from "@/lib/api/client";
import type { AnalysisDetail, AnalysisStats, AnalysisSummary, Health, Page } from "@/lib/api/types";
import type { AnalysisDepth, AnalysisMode, Language } from "@/lib/constants";

export interface CreateAnalysisInput {
  sourceCode: string;
  language: Language;
  mode: AnalysisMode;
  depth: AnalysisDepth;
  title?: string;
}

export interface HistoryFilters {
  q?: string;
  language?: Language | "";
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

/** The browser's zone decides where a calendar day starts for date filters and charts. */
function timeZone() {
  return Intl.DateTimeFormat().resolvedOptions().timeZone;
}

export const analysesApi = {
  create: (input: CreateAnalysisInput) =>
    apiRequest<AnalysisDetail>("/analyses", { method: "POST", body: input }),
  get: (id: string, signal?: AbortSignal) =>
    apiRequest<AnalysisDetail>(`/analyses/${encodeURIComponent(id)}`, { signal }),
  list: (filters: HistoryFilters, signal?: AbortSignal) =>
    apiRequest<Page<AnalysisSummary>>("/analyses", {
      query: { ...filters, tz: timeZone() },
      signal,
    }),
  stats: (days: number, signal?: AbortSignal) =>
    apiRequest<AnalysisStats>("/analyses/stats", { query: { days, tz: timeZone() }, signal }),
  remove: (id: string) =>
    apiRequest<null>(`/analyses/${encodeURIComponent(id)}`, { method: "DELETE" }),
};

export const systemApi = {
  health: (signal?: AbortSignal) => apiRequest<Health>("/health", { auth: false, signal }),
};

export const queryKeys = {
  analysis: (id: string) => ["analysis", id] as const,
  analyses: (filters: HistoryFilters) => ["analyses", filters] as const,
  analysesRoot: ["analyses"] as const,
  stats: (days: number) => ["analysis-stats", days] as const,
  statsRoot: ["analysis-stats"] as const,
  health: ["health"] as const,
};

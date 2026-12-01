"use client";

import { useQuery } from "@tanstack/react-query";

import { analysesApi, queryKeys } from "@/lib/api/analyses";
import type { AnalysisDetail } from "@/lib/api/types";

export function isFinished(analysis: Pick<AnalysisDetail, "status"> | undefined) {
  return analysis?.status === "COMPLETED" || analysis?.status === "FAILED";
}

/** Loads an analysis and keeps polling while it is still running. */
export function useAnalysis(id: string | null) {
  return useQuery({
    queryKey: queryKeys.analysis(id ?? "none"),
    queryFn: ({ signal }) => analysesApi.get(id as string, signal),
    enabled: id !== null,
    refetchInterval: (query) => (isFinished(query.state.data) ? false : 1000),
    // A finished analysis never changes.
    staleTime: (query) => (isFinished(query.state.data) ? Infinity : 0),
  });
}

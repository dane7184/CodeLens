"use client";

import { FlaskConical, Info, TriangleAlert } from "lucide-react";
import { useState } from "react";

import { CorrectedTab } from "@/components/analysis/results/corrected-tab";
import { ExplanationTab } from "@/components/analysis/results/explanation-tab";
import { FixesTab } from "@/components/analysis/results/fixes-tab";
import { IssuesTab } from "@/components/analysis/results/issues-tab";
import { OverviewTab } from "@/components/analysis/results/overview-tab";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import type { AnalysisDetail } from "@/lib/api/types";

export type ResultsTab = "overview" | "explanation" | "issues" | "fixes" | "corrected";

interface AnalysisResultsProps {
  analysis: AnalysisDetail;
  onShowLines?: (startLine: number, endLine: number) => void;
}

/** The five result tabs for a completed analysis. */
export function AnalysisResults({ analysis, onShowLines }: AnalysisResultsProps) {
  const [tab, setTab] = useState<ResultsTab>("overview");
  const fixCount = analysis.issues.filter((issue) => issue.suggestedFix || issue.correctedCode).length;
  const explainOnly = analysis.mode === "EXPLAIN";

  return (
    <div className="grid gap-4">
      {analysis.demoProvider && (
        <Alert>
          <FlaskConical aria-hidden="true" />
          <AlertTitle>Demo analyzer output</AlertTitle>
          <AlertDescription>
            No language model is configured, so this result comes from built-in pattern rules. It
            recognizes a few common defects and cannot explain what the code is for. Set{" "}
            <code>LLM_PROVIDER</code> and <code>LLM_API_KEY</code> on the server for real analysis.
          </AlertDescription>
        </Alert>
      )}

      {analysis.explanation.warnings.map((warning) => (
        <Alert key={warning}>
          <TriangleAlert className="text-warning" aria-hidden="true" />
          <AlertDescription>{warning}</AlertDescription>
        </Alert>
      ))}

      <Tabs value={tab} onValueChange={(value) => setTab(value as ResultsTab)}>
        <div className="overflow-x-auto">
          <TabsList>
            <TabsTrigger value="overview">Overview</TabsTrigger>
            <TabsTrigger value="explanation">Code explanation</TabsTrigger>
            <TabsTrigger value="issues">
              Detected issues
              <span className="rounded-full bg-muted px-1.5 text-[11px] tabular-nums">
                {analysis.issues.length}
              </span>
            </TabsTrigger>
            <TabsTrigger value="fixes">
              Suggested fixes
              <span className="rounded-full bg-muted px-1.5 text-[11px] tabular-nums">{fixCount}</span>
            </TabsTrigger>
            <TabsTrigger value="corrected">Corrected code</TabsTrigger>
          </TabsList>
        </div>

        <TabsContent value="overview" className="pt-2">
          <OverviewTab analysis={analysis} onOpenTab={setTab} />
        </TabsContent>
        <TabsContent value="explanation" className="pt-2">
          <ExplanationTab analysis={analysis} />
        </TabsContent>
        <TabsContent value="issues" className="pt-2">
          <IssuesTab analysis={analysis} onShowLines={onShowLines} />
        </TabsContent>
        <TabsContent value="fixes" className="pt-2">
          <FixesTab analysis={analysis} onShowLines={onShowLines} />
        </TabsContent>
        <TabsContent value="corrected" className="pt-2">
          <CorrectedTab analysis={analysis} />
        </TabsContent>
      </Tabs>

      {!explainOnly && (
        <p className="flex items-start gap-2 text-xs text-muted-foreground">
          <Info className="mt-0.5 size-3.5 shrink-0" aria-hidden="true" />
          Findings are potential issues from automated analysis, not confirmed bugs. Check each one
          against how the code is actually used before changing anything.
        </p>
      )}
    </div>
  );
}

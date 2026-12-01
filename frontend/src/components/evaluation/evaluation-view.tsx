"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { FlaskConical, Loader2, Play } from "lucide-react";
import { useEffect, useId, useState } from "react";
import { toast } from "sonner";

import { CaseResultsTable } from "@/components/evaluation/case-results-table";
import { DatasetList } from "@/components/evaluation/dataset-list";
import { MetricsTrendChart } from "@/components/evaluation/metrics-trend-chart";
import { OutcomeBar } from "@/components/evaluation/outcome-bar";
import { PageContainer, PageHeader } from "@/components/layout/page-header";
import { EmptyState, ErrorState } from "@/components/shared/states";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Skeleton } from "@/components/ui/skeleton";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { errorMessage } from "@/lib/api/client";
import { evaluationKeys, evaluationsApi, type EvaluationRun } from "@/lib/api/evaluations";
import { formatDateTime, formatPercent } from "@/lib/format";
import { cn } from "@/lib/utils";

function MetricTile({
  label,
  value,
  detail,
  tone,
}: {
  label: string;
  value: string;
  detail?: string;
  tone?: string;
}) {
  return (
    <div className="rounded-xl border bg-card p-4">
      <p className="text-sm text-muted-foreground">{label}</p>
      <p className={cn("mt-1.5 text-2xl font-semibold tracking-tight tabular-nums", tone)}>{value}</p>
      {detail && <p className="mt-1 text-xs text-muted-foreground tabular-nums">{detail}</p>}
    </div>
  );
}

function modelLabel(run: EvaluationRun) {
  if (run.demoProvider) return "Demo analyzer (pattern rules)";
  return [run.llmProvider, run.llmModel].filter(Boolean).join(" · ") || "Unknown model";
}

function RunResults({ run }: { run: EvaluationRun }) {
  const cases = run.cases ?? [];
  const errors = cases.filter((item) => item.outcome === "ERROR").length;
  const missed = run.falseNegatives - errors;
  const running = run.status === "RUNNING";

  return (
    <div className="grid gap-4">
      {run.demoProvider && (
        <Alert>
          <FlaskConical aria-hidden="true" />
          <AlertTitle>This run used the demo analyzer</AlertTitle>
          <AlertDescription>
            No language model was configured, so these numbers describe the built-in pattern rules.
            They say nothing about how a real model performs.
          </AlertDescription>
        </Alert>
      )}

      {run.status === "FAILED" && (
        <Alert variant="destructive">
          <AlertTitle>The run did not finish</AlertTitle>
          <AlertDescription>
            {run.errorMessage ?? "The evaluation run could not be completed."} Figures below cover
            only the cases that completed.
          </AlertDescription>
        </Alert>
      )}

      {running && (
        <section className="rounded-xl border bg-card p-4" aria-live="polite">
          <div className="flex items-center justify-between gap-3 text-sm">
            <span className="inline-flex items-center gap-2 font-medium">
              <Loader2 className="size-4 animate-spin text-primary" aria-hidden="true" />
              Running evaluation
            </span>
            <span className="tabular-nums text-muted-foreground">
              {run.completedCases} of {run.totalCases} cases
            </span>
          </div>
          <div
            className="mt-3 h-1.5 overflow-hidden rounded-full bg-muted"
            role="progressbar"
            aria-label="Evaluation progress"
            aria-valuemin={0}
            aria-valuemax={run.totalCases}
            aria-valuenow={run.completedCases}
          >
            <div
              className="h-full rounded-full bg-primary transition-[width]"
              style={{ width: `${(run.completedCases / Math.max(1, run.totalCases)) * 100}%` }}
            />
          </div>
        </section>
      )}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <MetricTile label="Total test cases" value={String(run.totalCases)} detail={running ? `${run.completedCases} completed so far` : undefined} />
        <MetricTile label="Correctly detected" value={String(run.truePositives)} detail="True positives" tone={run.truePositives > 0 ? "text-success" : undefined} />
        <MetricTile
          label="Missed issues"
          value={String(run.falseNegatives)}
          detail={errors > 0 ? `False negatives, including ${errors} failed ${errors === 1 ? "analysis" : "analyses"}` : "False negatives"}
          tone={run.falseNegatives > 0 ? "text-destructive" : undefined}
        />
        <MetricTile label="False positives" value={String(run.falsePositives)} detail="Incorrect issue reports" tone={run.falsePositives > 0 ? "text-warning" : undefined} />
        <MetricTile label="Detection rate" value={formatPercent(run.detectionRate, 1)} detail="TP / (TP + FN)" />
        <MetricTile label="Precision" value={formatPercent(run.precision, 1)} detail="TP / (TP + FP)" />
        <MetricTile label="F1 score" value={formatPercent(run.f1Score, 1)} detail="Harmonic mean of the two" />
        <MetricTile
          label="Fix validation success"
          value={formatPercent(run.fixValidationRate, 1)}
          detail={`${run.fixesValidated} of ${run.fixesAttempted} detected issues`}
        />
      </div>

      <section className="rounded-xl border bg-card p-4">
        <h2 className="text-sm font-medium">Outcome by test case</h2>
        <p className="mt-0.5 text-xs text-muted-foreground">
          {modelLabel(run)}
          {run.staticTools.length > 0 && ` · static analysis: ${run.staticTools.join(", ")}`}
        </p>
        <div className="mt-4">
          <OutcomeBar detected={run.truePositives} missed={Math.max(0, missed)} errors={errors} pending={run.totalCases - run.completedCases} />
        </div>
      </section>

      <section className="overflow-hidden rounded-xl border bg-card">
        <h2 className="border-b px-4 py-3 text-sm font-medium">Results by test case</h2>
        {cases.length === 0 ? (
          <p className="p-6 text-center text-sm text-muted-foreground">
            {running ? "Results appear here as each case finishes." : "No case results were recorded."}
          </p>
        ) : (
          <CaseResultsTable cases={cases} />
        )}
      </section>
    </div>
  );
}

export function EvaluationView() {
  const selectId = useId();
  const queryClient = useQueryClient();
  const [selectedId, setSelectedId] = useState<string | null>(null);

  const runs = useQuery({
    queryKey: evaluationKeys.runs,
    queryFn: ({ signal }) => evaluationsApi.runs(signal),
    // Keep the list fresh while any run is in progress.
    refetchInterval: (query) => (query.state.data?.some((run) => run.status === "RUNNING") ? 2000 : false),
  });

  const activeId = selectedId ?? runs.data?.[0]?.id ?? null;

  const run = useQuery({
    queryKey: evaluationKeys.run(activeId ?? "none"),
    queryFn: ({ signal }) => evaluationsApi.run(activeId as string, signal),
    enabled: activeId !== null,
    refetchInterval: (query) => (query.state.data?.status === "RUNNING" ? 1500 : false),
  });

  const runStatus = run.data?.status;
  useEffect(() => {
    if (runStatus && runStatus !== "RUNNING") {
      void queryClient.invalidateQueries({ queryKey: evaluationKeys.runs });
    }
  }, [runStatus, queryClient]);

  const start = useMutation({
    mutationFn: evaluationsApi.start,
    onSuccess: (created) => {
      queryClient.setQueryData(evaluationKeys.run(created.id), { ...created, cases: [] });
      setSelectedId(created.id);
      void queryClient.invalidateQueries({ queryKey: evaluationKeys.runs });
    },
    onError: (error) => toast.error(errorMessage(error)),
  });

  const anyRunning = runs.data?.some((item) => item.status === "RUNNING") ?? false;
  const runItems = (runs.data ?? []).map((item) => ({
    value: item.id,
    label: `${formatDateTime(item.createdAt)} · ${item.status === "RUNNING" ? "running" : item.status === "FAILED" ? "failed" : `F1 ${formatPercent(item.f1Score)}`}`,
  }));

  return (
    <PageContainer>
      <PageHeader
        title="Evaluation"
        description="Measures detection quality against a fixed set of ten snippets, each with one known defect."
        actions={
          <Button onClick={() => start.mutate()} disabled={start.isPending || anyRunning}>
            {start.isPending || anyRunning ? (
              <Loader2 className="animate-spin" aria-hidden="true" />
            ) : (
              <Play aria-hidden="true" />
            )}
            {anyRunning ? "Run in progress" : "Run evaluation"}
          </Button>
        }
      />

      <Tabs defaultValue="results">
        <TabsList>
          <TabsTrigger value="results">Results</TabsTrigger>
          <TabsTrigger value="dataset">Dataset</TabsTrigger>
          <TabsTrigger value="method">How it is scored</TabsTrigger>
        </TabsList>

        <TabsContent value="results" className="grid gap-4 pt-2">
          {runs.isPending ? (
            <div className="grid gap-4" role="status" aria-label="Loading evaluation runs">
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                {Array.from({ length: 8 }, (_, index) => (
                  <Skeleton key={index} className="h-24" />
                ))}
              </div>
              <Skeleton className="h-64" />
            </div>
          ) : runs.isError ? (
            <div className="rounded-lg border">
              <ErrorState
                title="Evaluation runs could not be loaded"
                error={runs.error}
                onRetry={() => void runs.refetch()}
              />
            </div>
          ) : runs.data.length === 0 && !run.data ? (
            <div className="rounded-lg border border-dashed">
              <EmptyState
                icon={FlaskConical}
                title="No evaluation runs yet"
                description="A run analyzes all ten test cases with the configured model and scores the findings. It makes one model request per case."
                action={
                  <Button onClick={() => start.mutate()} disabled={start.isPending}>
                    <Play aria-hidden="true" />
                    Run evaluation
                  </Button>
                }
              />
            </div>
          ) : (
            <>
              {runItems.length > 1 && activeId && (
                <div className="flex flex-wrap items-center gap-2">
                  <Label htmlFor={selectId}>Run</Label>
                  <Select items={runItems} value={activeId} onValueChange={(value) => setSelectedId(value as string)}>
                    <SelectTrigger id={selectId} className="min-w-64">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {runItems.map((item) => (
                        <SelectItem key={item.value} value={item.value}>
                          {item.label}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </div>
              )}

              {run.isPending ? (
                <Skeleton className="h-72" />
              ) : run.isError ? (
                <div className="rounded-lg border">
                  <ErrorState
                    title="The run could not be loaded"
                    error={run.error}
                    onRetry={() => void run.refetch()}
                  />
                </div>
              ) : (
                <RunResults run={run.data} />
              )}

              <section className="rounded-xl border bg-card p-4">
                <h2 className="text-sm font-medium">Metrics across runs</h2>
                <p className="mt-0.5 text-xs text-muted-foreground">
                  Completed runs, oldest to newest. Runs made with different models are not directly
                  comparable.
                </p>
                <div className="mt-4">
                  <MetricsTrendChart runs={runs.data} />
                </div>
              </section>
            </>
          )}
        </TabsContent>

        <TabsContent value="dataset" className="pt-2">
          <DatasetList />
        </TabsContent>

        <TabsContent value="method" className="pt-2">
          <div className="grid max-w-3xl gap-5 rounded-xl border bg-card p-5 text-sm leading-relaxed">
            <div>
              <h2 className="font-medium">What a run does</h2>
              <p className="mt-1.5 text-muted-foreground">
                Each test case goes through the same pipeline as your own submissions: static
                analysis, then the model, in full-analysis mode at standard depth. The dataset and
                the scoring rules are fixed, so runs can be compared.
              </p>
            </div>
            <div>
              <h2 className="font-medium">When a finding counts as correct</h2>
              <ul className="mt-1.5 grid list-disc gap-1.5 pl-5 text-muted-foreground">
                <li>
                  <span className="text-foreground">Location:</span> its lines overlap the expected
                  lines, allowing one line either side. A finding without a location never counts.
                </li>
                <li>
                  <span className="text-foreground">Substance:</span> its title, description and
                  root cause mention the defect itself, using terms from every keyword group defined
                  for the case.
                </li>
                <li>
                  Category and severity are not used. A finding is not correct just because it has
                  the right label.
                </li>
              </ul>
            </div>
            <div>
              <h2 className="font-medium">What counts as a false positive</h2>
              <p className="mt-1.5 text-muted-foreground">
                Any other reported finding, with three exceptions that are ignored: a second finding
                for the same expected issue, findings of Info severity, and findings that match a
                secondary observation the case explicitly tolerates.
              </p>
            </div>
            <div>
              <h2 className="font-medium">Metrics</h2>
              <dl className="mt-1.5 grid gap-1 font-mono text-[14px] text-muted-foreground">
                <div>Detection rate = TP / (TP + FN)</div>
                <div>Precision = TP / (TP + FP)</div>
                <div>F1 = 2 × Precision × Recall / (Precision + Recall)</div>
              </dl>
              <p className="mt-2 text-muted-foreground">
                A case whose analysis failed counts as missed. A ratio with a zero denominator is
                shown as a dash.
              </p>
            </div>
            <div>
              <h2 className="font-medium">Fix validation</h2>
              <p className="mt-1.5 text-muted-foreground">
                For each detected issue, the suggested code is checked against patterns defined for
                the case: the constructs a real fix needs must be present, and the defective
                construct must be gone. Suggested code is never executed, so this is a structural
                check rather than proof that the fix is correct.
              </p>
            </div>
          </div>
        </TabsContent>
      </Tabs>
    </PageContainer>
  );
}

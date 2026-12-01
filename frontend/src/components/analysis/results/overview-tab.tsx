"use client";

import { ArrowRight } from "lucide-react";

import { SEVERITY_STYLES, SeverityDot } from "@/components/analysis/badges";
import type { ResultsTab } from "@/components/analysis/results/analysis-results";
import { Button } from "@/components/ui/button";
import type { AnalysisDetail } from "@/lib/api/types";
import {
  DEPTH_META,
  LANGUAGE_META,
  MODE_META,
  SEVERITIES,
  SEVERITY_LABELS,
} from "@/lib/constants";
import { formatDateTime, formatLineRange, pluralize } from "@/lib/format";
import { cn } from "@/lib/utils";

function Panel({
  title,
  action,
  children,
  className,
}: {
  title: string;
  action?: React.ReactNode;
  children: React.ReactNode;
  className?: string;
}) {
  return (
    <section className={cn("rounded-lg border bg-card p-4", className)}>
      <div className="flex items-center justify-between gap-2">
        <h3 className="text-sm font-medium">{title}</h3>
        {action}
      </div>
      <div className="mt-3">{children}</div>
    </section>
  );
}

function OpenTab({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <Button variant="ghost" size="xs" onClick={onClick} className="text-muted-foreground">
      {label}
      <ArrowRight data-icon="inline-end" aria-hidden="true" />
    </Button>
  );
}

interface OverviewTabProps {
  analysis: AnalysisDetail;
  onOpenTab: (tab: ResultsTab) => void;
}

export function OverviewTab({ analysis, onOpenTab }: OverviewTabProps) {
  const { explanation, issues } = analysis;
  const explainOnly = analysis.mode === "EXPLAIN";
  const topRisks = issues.slice(0, 4);
  const flow = explanation.executionFlow.slice(0, 5);
  const components = explanation.components.slice(0, 8);

  const details: [string, string][] = [
    ["Language", LANGUAGE_META[analysis.language].label],
    ["Mode", MODE_META[analysis.mode].label],
    ["Depth", DEPTH_META[analysis.depth].label],
    [
      "Model",
      analysis.demoProvider
        ? "Demo analyzer (pattern rules)"
        : [analysis.llmProvider, analysis.llmModel].filter(Boolean).join(" · ") || "—",
    ],
    [
      "Static analysis",
      explainOnly
        ? "Not run in explain mode"
        : analysis.staticTools.length > 0
          ? analysis.staticTools.join(", ")
          : "No analyzer ran",
    ],
    ["Completed", analysis.completedAt ? formatDateTime(analysis.completedAt) : "—"],
  ];

  return (
    <div className="grid gap-4 lg:grid-cols-3">
      <Panel title="What the code does" className="lg:col-span-2">
        <p className="text-sm leading-relaxed">{analysis.summary}</p>
      </Panel>

      <Panel
        title={explainOnly ? "Issues" : pluralize(issues.length, "potential issue")}
        action={
          issues.length > 0 ? <OpenTab label="View all" onClick={() => onOpenTab("issues")} /> : undefined
        }
      >
        {explainOnly ? (
          <p className="text-sm text-muted-foreground">
            Issue detection is not part of explain mode. Run a bug, security or full analysis to
            look for defects.
          </p>
        ) : (
          <dl className="grid grid-cols-5 gap-1 text-center">
            {SEVERITIES.map((severity) => {
              const count = analysis.severityCounts[severity] ?? 0;
              return (
                <div key={severity} className="rounded-md border bg-background/40 px-1 py-2">
                  <dd
                    className={cn(
                      "text-lg font-semibold tabular-nums",
                      count > 0 ? SEVERITY_STYLES[severity].text : "text-muted-foreground/60",
                    )}
                  >
                    {count}
                  </dd>
                  <dt className="text-[11px] text-muted-foreground">{SEVERITY_LABELS[severity]}</dt>
                </div>
              );
            })}
          </dl>
        )}
      </Panel>

      <Panel
        title="Main execution flow"
        className="lg:col-span-2"
        action={
          explanation.executionFlow.length > flow.length ? (
            <OpenTab label="Full explanation" onClick={() => onOpenTab("explanation")} />
          ) : undefined
        }
      >
        {flow.length > 0 ? (
          <ol className="grid gap-2.5">
            {flow.map((step) => (
              <li key={step.step} className="flex gap-3 text-sm leading-relaxed">
                <span className="mt-0.5 font-mono text-xs text-primary tabular-nums">
                  {String(step.step).padStart(2, "0")}
                </span>
                <span>{step.description}</span>
              </li>
            ))}
          </ol>
        ) : (
          <p className="text-sm text-muted-foreground">No execution flow was returned.</p>
        )}
      </Panel>

      <Panel title="Important functions and classes">
        {components.length > 0 ? (
          <ul className="flex flex-wrap gap-1.5">
            {components.map((component) => (
              <li
                key={component.name}
                title={component.description}
                className="max-w-full truncate rounded-md border bg-background/40 px-2 py-1 font-mono text-xs"
              >
                {component.name}
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-sm text-muted-foreground">No named components were identified.</p>
        )}
      </Panel>

      {!explainOnly && (
        <Panel title="Potential risks" className="lg:col-span-2">
          {topRisks.length > 0 ? (
            <ul className="grid gap-2.5">
              {topRisks.map((issue) => (
                <li key={issue.id} className="flex items-start gap-2.5 text-sm">
                  <SeverityDot severity={issue.severity} className="mt-1.5" />
                  <div className="min-w-0">
                    <span className="font-medium">{issue.title}</span>
                    <span className="text-muted-foreground">
                      {" · "}
                      {SEVERITY_LABELS[issue.severity]}
                      {" · "}
                      {formatLineRange(issue.startLine, issue.endLine)}
                    </span>
                  </div>
                </li>
              ))}
            </ul>
          ) : (
            <p className="text-sm text-muted-foreground">
              No potential issues were reported for this code. That is not a guarantee that it is
              free of defects.
            </p>
          )}
        </Panel>
      )}

      <Panel title="Analysis details" className={explainOnly ? "lg:col-span-3" : undefined}>
        <dl className="grid gap-2 text-sm">
          {details.map(([label, value]) => (
            <div key={label} className="flex justify-between gap-4">
              <dt className="shrink-0 text-muted-foreground">{label}</dt>
              <dd className="min-w-0 truncate text-right" title={value}>
                {value}
              </dd>
            </div>
          ))}
        </dl>
      </Panel>
    </div>
  );
}

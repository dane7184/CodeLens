"use client";

import { ShieldCheck } from "lucide-react";
import { useMemo, useState } from "react";

import { SeverityDot } from "@/components/analysis/badges";
import { IssueCard } from "@/components/analysis/results/issue-card";
import { EmptyState } from "@/components/shared/states";
import type { AnalysisDetail } from "@/lib/api/types";
import { SEVERITIES, SEVERITY_LABELS, type Severity } from "@/lib/constants";
import { pluralize } from "@/lib/format";
import { cn } from "@/lib/utils";

interface IssuesTabProps {
  analysis: AnalysisDetail;
  onShowLines?: (startLine: number, endLine: number) => void;
}

export function IssuesTab({ analysis, onShowLines }: IssuesTabProps) {
  const [hidden, setHidden] = useState<Set<Severity>>(new Set());
  const { issues } = analysis;
  const present = useMemo(
    () => SEVERITIES.filter((severity) => (analysis.severityCounts[severity] ?? 0) > 0),
    [analysis.severityCounts],
  );
  const visible = issues.filter((issue) => !hidden.has(issue.severity));

  if (analysis.mode === "EXPLAIN") {
    return (
      <EmptyState
        icon={ShieldCheck}
        title="Issue detection was not requested"
        description="This analysis ran in explain mode. Run a bug, security or full analysis to look for defects."
      />
    );
  }

  if (issues.length === 0) {
    return (
      <EmptyState
        icon={ShieldCheck}
        title="No potential issues reported"
        description="Nothing was flagged in this code. Automated analysis can miss defects, so this is not a guarantee."
      />
    );
  }

  const toggle = (severity: Severity) =>
    setHidden((current) => {
      const next = new Set(current);
      if (next.has(severity)) next.delete(severity);
      else next.add(severity);
      return next;
    });

  return (
    <div className="grid gap-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-muted-foreground" aria-live="polite">
          Showing {visible.length} of {pluralize(issues.length, "potential issue")}
        </p>
        {present.length > 1 && (
          <div className="flex flex-wrap gap-1.5" role="group" aria-label="Filter by severity">
            {present.map((severity) => {
              const active = !hidden.has(severity);
              return (
                <button
                  key={severity}
                  type="button"
                  aria-pressed={active}
                  onClick={() => toggle(severity)}
                  className={cn(
                    "inline-flex h-7 items-center gap-1.5 rounded-md border px-2 text-xs outline-none transition-colors focus-visible:ring-2 focus-visible:ring-ring",
                    active ? "bg-muted text-foreground" : "text-muted-foreground opacity-60 hover:opacity-100",
                  )}
                >
                  <SeverityDot severity={severity} />
                  {SEVERITY_LABELS[severity]}
                  <span className="tabular-nums">{analysis.severityCounts[severity]}</span>
                </button>
              );
            })}
          </div>
        )}
      </div>

      {visible.length === 0 ? (
        <p className="rounded-lg border border-dashed p-6 text-center text-sm text-muted-foreground">
          Every severity is filtered out. Turn one back on to see its issues.
        </p>
      ) : (
        visible.map((issue, index) => (
          <IssueCard key={issue.id} issue={issue} defaultOpen={index === 0} onShowLines={onShowLines} />
        ))
      )}
    </div>
  );
}

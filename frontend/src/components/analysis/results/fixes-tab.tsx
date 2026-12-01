"use client";

import { Crosshair, Wrench } from "lucide-react";

import { SeverityBadge, SourceBadge } from "@/components/analysis/badges";
import { CodeBlock, EmptyState } from "@/components/shared/states";
import type { AnalysisDetail } from "@/lib/api/types";
import { formatLineRange } from "@/lib/format";

interface FixesTabProps {
  analysis: AnalysisDetail;
  onShowLines?: (startLine: number, endLine: number) => void;
}

export function FixesTab({ analysis, onShowLines }: FixesTabProps) {
  const fixes = analysis.issues.filter((issue) => issue.suggestedFix || issue.correctedCode);

  if (fixes.length === 0) {
    return (
      <EmptyState
        icon={Wrench}
        title="No suggested fixes"
        description={
          analysis.issues.length === 0
            ? "There are no reported issues to fix."
            : "The reported issues came without a suggested fix. Findings from static analysis tools describe the problem but do not propose a change."
        }
      />
    );
  }

  return (
    <div className="grid gap-3">
      <p className="text-sm text-muted-foreground">
        Suggestions only. Nothing here has been applied to your code or executed.
      </p>
      {fixes.map((issue) => (
        <article key={issue.id} className="rounded-lg border bg-card p-4">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="mr-1 font-medium">{issue.title}</h3>
            <SeverityBadge severity={issue.severity} />
            <SourceBadge issue={issue} />
            {issue.startLine != null && onShowLines ? (
              <button
                type="button"
                onClick={() => onShowLines(issue.startLine as number, issue.endLine ?? (issue.startLine as number))}
                className="inline-flex h-5 items-center gap-1 rounded-full border px-2 font-mono text-[11px] text-muted-foreground outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring"
              >
                <Crosshair className="size-3" aria-hidden="true" />
                {formatLineRange(issue.startLine, issue.endLine)}
              </button>
            ) : (
              <span className="font-mono text-[11px] text-muted-foreground">
                {formatLineRange(issue.startLine, issue.endLine)}
              </span>
            )}
          </div>
          {issue.suggestedFix && <p className="mt-3 text-sm leading-relaxed">{issue.suggestedFix}</p>}
          {issue.correctedCode && <CodeBlock code={issue.correctedCode} className="mt-3" />}
        </article>
      ))}
    </div>
  );
}

"use client";

import { Columns2, GitCompareArrows, Rows2 } from "lucide-react";
import { useState } from "react";

import { SeverityDot } from "@/components/analysis/badges";
import { CodeDiff } from "@/components/analysis/code-editor";
import { CopyButton, EmptyState } from "@/components/shared/states";
import { Button } from "@/components/ui/button";
import { useMediaQuery } from "@/hooks/use-media-query";
import type { AnalysisDetail } from "@/lib/api/types";
import { formatLineRange } from "@/lib/format";

/** Side-by-side comparison of the submitted code and the suggested version. */
export function CorrectedTab({ analysis }: { analysis: AnalysisDetail }) {
  const wide = useMediaQuery("(min-width: 900px)");
  const [preferInline, setPreferInline] = useState(false);
  const sideBySide = wide && !preferInline;
  const corrected = analysis.correctedCode;

  if (!corrected) {
    return (
      <EmptyState
        icon={GitCompareArrows}
        title="No corrected version available"
        description={
          analysis.mode === "EXPLAIN"
            ? "Explain mode does not suggest changes."
            : analysis.issues.length === 0
              ? "No issues were reported, so there is nothing to change."
              : "The analysis did not return a complete corrected file. Individual suggestions are listed under Suggested fixes."
        }
      />
    );
  }

  const changes = analysis.issues.filter((issue) => issue.suggestedFix);
  const lineCount = Math.max(analysis.sourceCode.split("\n").length, corrected.split("\n").length);
  const height = Math.min(640, Math.max(260, lineCount * 20 + 40));

  return (
    <div className="grid gap-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm text-muted-foreground">
          Your original code is unchanged. Copy the suggestion when you are ready to use it.
        </p>
        <div className="flex items-center gap-2">
          {wide && (
            <Button
              variant="outline"
              size="sm"
              aria-pressed={preferInline}
              onClick={() => setPreferInline((value) => !value)}
            >
              {preferInline ? <Columns2 aria-hidden="true" /> : <Rows2 aria-hidden="true" />}
              {preferInline ? "Side by side" : "Inline"}
            </Button>
          )}
          <CopyButton text={corrected} label="Copy corrected code" variant="default" />
        </div>
      </div>

      <div className="overflow-hidden rounded-xl border bg-card">
        {sideBySide && (
          <div className="grid grid-cols-2 border-b text-xs text-muted-foreground" aria-hidden="true">
            <span className="px-4 py-2">Original</span>
            <span className="border-l px-4 py-2">Suggested</span>
          </div>
        )}
        <div style={{ height }}>
          <CodeDiff
            original={analysis.sourceCode}
            modified={corrected}
            language={analysis.language}
            sideBySide={sideBySide}
          />
        </div>
      </div>

      {changes.length > 0 && (
        <section className="rounded-xl border bg-card p-4">
          <h3 className="text-sm font-medium">What changed and why</h3>
          <ul className="mt-3 grid gap-3">
            {changes.map((issue) => (
              <li key={issue.id} className="flex items-start gap-2.5 text-sm leading-relaxed">
                <SeverityDot severity={issue.severity} className="mt-2" />
                <div>
                  <span className="font-medium">{issue.title}</span>
                  <span className="font-mono text-xs text-muted-foreground">
                    {" · "}
                    {formatLineRange(issue.startLine, issue.endLine)}
                  </span>
                  <p className="text-muted-foreground">{issue.suggestedFix}</p>
                </div>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}

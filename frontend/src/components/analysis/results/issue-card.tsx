"use client";

import { ChevronDown, Crosshair } from "lucide-react";
import { useId, useState } from "react";

import {
  CategoryBadge,
  ConfidenceBadge,
  SeverityBadge,
  SourceBadge,
} from "@/components/analysis/badges";
import { CodeBlock } from "@/components/shared/states";
import { Button } from "@/components/ui/button";
import type { Issue } from "@/lib/api/types";
import { formatLineRange } from "@/lib/format";
import { cn } from "@/lib/utils";

function Section({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <div>
      <h4 className="text-xs font-medium tracking-wide text-muted-foreground uppercase">{title}</h4>
      <div className="mt-1.5 text-sm leading-relaxed">{children}</div>
    </div>
  );
}

interface IssueCardProps {
  issue: Issue;
  defaultOpen?: boolean;
  /** When given, the location becomes a button that reveals the lines in the editor. */
  onShowLines?: (startLine: number, endLine: number) => void;
}

export function IssueCard({ issue, defaultOpen = false, onShowLines }: IssueCardProps) {
  const [open, setOpen] = useState(defaultOpen);
  const panelId = useId();
  const location = formatLineRange(issue.startLine, issue.endLine);
  const hasDetails =
    issue.rootCause || issue.impact || issue.suggestedFix || issue.correctedCode || issue.ruleId;

  return (
    <article className="rounded-xl border bg-card">
      <div className="p-4">
        <div className="flex items-start justify-between gap-3">
          <h3 className="font-medium leading-snug">{issue.title}</h3>
          {hasDetails && (
            <Button
              variant="ghost"
              size="icon-sm"
              aria-expanded={open}
              aria-controls={panelId}
              aria-label={open ? `Hide details for ${issue.title}` : `Show details for ${issue.title}`}
              onClick={() => setOpen((value) => !value)}
            >
              <ChevronDown className={cn("transition-transform", open && "rotate-180")} aria-hidden="true" />
            </Button>
          )}
        </div>

        <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
          <SeverityBadge severity={issue.severity} />
          <CategoryBadge category={issue.category} />
          <ConfidenceBadge confidence={issue.confidence} />
          <SourceBadge issue={issue} />
          {issue.startLine != null && onShowLines ? (
            <button
              type="button"
              onClick={() => onShowLines(issue.startLine as number, issue.endLine ?? (issue.startLine as number))}
              className="inline-flex h-5 items-center gap-1 rounded-full border px-2 font-mono text-[12px] text-muted-foreground outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring"
            >
              <Crosshair className="size-3" aria-hidden="true" />
              {location}
            </button>
          ) : (
            <span className="inline-flex h-5 items-center rounded-full border px-2 font-mono text-[12px] text-muted-foreground">
              {location}
            </span>
          )}
        </div>

        <p className="mt-3 text-sm leading-relaxed text-foreground/90">{issue.description}</p>
      </div>

      {hasDetails && open && (
        <div id={panelId} className="grid gap-4 border-t p-4">
          {issue.rootCause && <Section title="Why it happens">{issue.rootCause}</Section>}
          {issue.impact && <Section title="Potential impact">{issue.impact}</Section>}
          {issue.suggestedFix && <Section title="Suggested fix">{issue.suggestedFix}</Section>}
          {issue.correctedCode && (
            <Section title="Corrected code">
              <CodeBlock code={issue.correctedCode} />
            </Section>
          )}
          {issue.ruleId && (
            <p className="font-mono text-xs text-muted-foreground">
              Rule: {issue.tool ? `${issue.tool} · ` : ""}
              {issue.ruleId}
            </p>
          )}
        </div>
      )}
    </article>
  );
}

import { Bot, Combine, Wrench } from "lucide-react";

import type { Issue } from "@/lib/api/types";
import { CATEGORY_LABELS, SEVERITY_LABELS, type Category, type Severity } from "@/lib/constants";
import { formatPercent } from "@/lib/format";
import { cn } from "@/lib/utils";

const pill =
  "inline-flex h-[22px] shrink-0 items-center gap-1 rounded-full border px-2.5text-[12px] font-medium whitespace-nowrap";

/** One place for severity colors, so every badge, marker and chart agrees. */
export const SEVERITY_STYLES: Record<Severity, { badge: string; dot: string; text: string }> = {
  CRITICAL: {
    badge: "border-severity-critical/30 bg-severity-critical/15 text-severity-critical",
    dot: "bg-severity-critical",
    text: "text-severity-critical",
  },
  HIGH: {
    badge: "border-severity-high/30 bg-severity-high/15 text-severity-high",
    dot: "bg-severity-high",
    text: "text-severity-high",
  },
  MEDIUM: {
    badge: "border-severity-medium/30 bg-severity-medium/15 text-severity-medium",
    dot: "bg-severity-medium",
    text: "text-severity-medium",
  },
  LOW: {
    badge: "border-severity-low/30 bg-severity-low/15 text-severity-low",
    dot: "bg-severity-low",
    text: "text-severity-low",
  },
  INFO: {
    badge: "border-severity-info/30 bg-severity-info/15 text-severity-info",
    dot: "bg-severity-info",
    text: "text-severity-info",
  },
};

export function SeverityBadge({ severity, className }: { severity: Severity; className?: string }) {
  return (
    <span className={cn(pill, SEVERITY_STYLES[severity].badge, className)}>
      <span className="sr-only">Severity: </span>
      {SEVERITY_LABELS[severity]}
    </span>
  );
}

export function SeverityDot({ severity, className }: { severity: Severity; className?: string }) {
  return (
    <span
      aria-hidden="true"
      className={cn("inline-block size-2 shrink-0 rounded-full", SEVERITY_STYLES[severity].dot, className)}
    />
  );
}

export function CategoryBadge({ category }: { category: Category }) {
  return (
    <span className={cn(pill, "text-muted-foreground")}>
      <span className="sr-only">Category: </span>
      {CATEGORY_LABELS[category]}
    </span>
  );
}

/** Says who reported the finding: the model, a static analyzer, or both. */
export function SourceBadge({ issue }: { issue: Pick<Issue, "sourceType" | "tool"> }) {
  const tool = issue.tool ?? "static analysis";
  if (issue.sourceType === "STATIC") {
    return (
      <span className={cn(pill, "text-muted-foreground")} title={`Reported by ${tool}, a rule-based tool`}>
        <Wrench className="size-3" aria-hidden="true" />
        <span className="sr-only">Source: </span>
        {tool}
      </span>
    );
  }
  if (issue.sourceType === "MERGED") {
    return (
      <span
        className={cn(pill, "border-primary/30 text-primary")}
        title={`Reported by both the AI model and ${tool}`}
      >
        <Combine className="size-3" aria-hidden="true" />
        <span className="sr-only">Source: </span>
        AI + {tool}
      </span>
    );
  }
  return (
    <span className={cn(pill, "text-muted-foreground")} title="Reported by the AI model">
      <Bot className="size-3" aria-hidden="true" />
      <span className="sr-only">Source: </span>
      AI
    </span>
  );
}

export function ConfidenceBadge({ confidence }: { confidence: number | null }) {
  if (confidence == null) {
    return (
      <span className={cn(pill, "text-muted-foreground")} title="Rule-based findings have no model confidence">
        Rule match
      </span>
    );
  }
  return (
    <span
      className={cn(pill, "text-muted-foreground tabular-nums")}
      title="The model's own estimate that this is a real defect"
    >
      Confidence {formatPercent(confidence)}
    </span>
  );
}

import { SeverityDot } from "@/components/analysis/badges";
import type { SeverityCounts } from "@/lib/api/types";
import { SEVERITIES, SEVERITY_LABELS } from "@/lib/constants";

/** Compact per-severity counts for list rows, e.g. "● 1 Critical ● 2 High". */
export function SeveritySummary({ counts, total }: { counts: SeverityCounts; total: number }) {
  if (total === 0) {
    return <span className="text-sm text-muted-foreground">No issues</span>;
  }
  return (
    <ul className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
      {SEVERITIES.filter((severity) => (counts[severity] ?? 0) > 0).map((severity) => (
        <li key={severity} className="inline-flex items-center gap-1.5 whitespace-nowrap">
          <SeverityDot severity={severity} />
          <span className="tabular-nums">{counts[severity]}</span>
          <span className="text-muted-foreground">{SEVERITY_LABELS[severity]}</span>
        </li>
      ))}
    </ul>
  );
}

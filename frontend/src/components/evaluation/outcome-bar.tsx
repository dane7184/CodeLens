import { cn } from "@/lib/utils";

interface OutcomeBarProps {
  detected: number;
  missed: number;
  errors: number;
  pending: number;
}

/**
 * One segmented bar of case outcomes. Every segment is also named and counted
 * in the legend beneath it, so the reading never depends on color.
 */
export function OutcomeBar({ detected, missed, errors, pending }: OutcomeBarProps) {
  const segments = [
    { key: "detected", label: "Detected", count: detected, className: "bg-success" },
    { key: "missed", label: "Missed", count: missed, className: "bg-destructive" },
    { key: "errors", label: "Analysis failed", count: errors, className: "bg-warning" },
    { key: "pending", label: "Not run yet", count: pending, className: "bg-muted-foreground/30" },
  ].filter((segment) => segment.count > 0);
  const total = segments.reduce((sum, segment) => sum + segment.count, 0);

  if (total === 0) {
    return <p className="text-sm text-muted-foreground">No cases have been evaluated.</p>;
  }

  return (
    <div>
      <div className="flex h-3 gap-0.5 overflow-hidden rounded-full" aria-hidden="true">
        {segments.map((segment) => (
          <div
            key={segment.key}
            className={cn("h-full first:rounded-l-full last:rounded-r-full", segment.className)}
            style={{ width: `${(segment.count / total) * 100}%` }}
          />
        ))}
      </div>
      <ul className="mt-3 flex flex-wrap gap-x-5 gap-y-1.5 text-sm">
        {segments.map((segment) => (
          <li key={segment.key} className="inline-flex items-center gap-2">
            <span className={cn("size-2.5 rounded-sm", segment.className)} aria-hidden="true" />
            <span>{segment.label}</span>
            <span className="tabular-nums text-muted-foreground">
              {segment.count} of {total}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}

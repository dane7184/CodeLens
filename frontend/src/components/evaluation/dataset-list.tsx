"use client";

import { useQuery } from "@tanstack/react-query";
import { ChevronDown } from "lucide-react";
import { useState } from "react";

import { CategoryBadge, SeverityBadge } from "@/components/analysis/badges";
import { CodeBlock, ErrorState } from "@/components/shared/states";
import { Skeleton } from "@/components/ui/skeleton";
import { evaluationKeys, evaluationsApi } from "@/lib/api/evaluations";
import { LANGUAGE_META } from "@/lib/constants";
import { formatLineRange } from "@/lib/format";
import { cn } from "@/lib/utils";

/** The fixed benchmark: each case with its defective code and reference fix. */
export function DatasetList() {
  const [openId, setOpenId] = useState<string | null>(null);
  const datasets = useQuery({
    queryKey: evaluationKeys.datasets,
    queryFn: ({ signal }) => evaluationsApi.datasets(signal),
    staleTime: Infinity,
  });

  if (datasets.isPending) {
    return (
      <div className="grid gap-2" role="status" aria-label="Loading dataset">
        {Array.from({ length: 5 }, (_, index) => (
          <Skeleton key={index} className="h-14" />
        ))}
      </div>
    );
  }

  if (datasets.isError) {
    return (
      <div className="rounded-lg border">
        <ErrorState
          title="The dataset could not be loaded"
          error={datasets.error}
          onRetry={() => void datasets.refetch()}
        />
      </div>
    );
  }

  return (
    <ol className="grid gap-2">
      {datasets.data.map((dataset, index) => {
        const open = openId === dataset.id;
        const panelId = `dataset-${dataset.id}`;
        return (
          <li key={dataset.id} className="rounded-lg border bg-card">
            <button
              type="button"
              aria-expanded={open}
              aria-controls={panelId}
              onClick={() => setOpenId(open ? null : dataset.id)}
              className="flex w-full items-center gap-3 rounded-lg px-4 py-3 text-left outline-none focus-visible:ring-2 focus-visible:ring-ring"
            >
              <span className="font-mono text-xs text-muted-foreground tabular-nums">
                {String(index + 1).padStart(2, "0")}
              </span>
              <span className="min-w-0 flex-1">
                <span className="block font-medium">{dataset.title}</span>
                <span className="block text-xs text-muted-foreground">
                  {LANGUAGE_META[dataset.language].label} ·{" "}
                  {formatLineRange(dataset.expectedStartLine, dataset.expectedEndLine)}
                </span>
              </span>
              <span className="hidden items-center gap-1.5 sm:flex">
                <SeverityBadge severity={dataset.severity} />
                <CategoryBadge category={dataset.category} />
              </span>
              <ChevronDown
                className={cn("size-4 shrink-0 text-muted-foreground transition-transform", open && "rotate-180")}
                aria-hidden="true"
              />
            </button>
            {open && (
              <div id={panelId} className="grid gap-4 border-t p-4 text-sm">
                <div>
                  <h3 className="text-xs font-medium tracking-wide text-muted-foreground uppercase">
                    Expected issue
                  </h3>
                  <p className="mt-1 leading-relaxed">{dataset.expectedIssue}</p>
                </div>
                <div className="grid gap-4 lg:grid-cols-2">
                  <div className="min-w-0">
                    <h3 className="mb-1.5 text-xs font-medium tracking-wide text-muted-foreground uppercase">
                      Source with the defect
                    </h3>
                    <CodeBlock code={dataset.sourceCode} />
                  </div>
                  <div className="min-w-0">
                    <h3 className="mb-1.5 text-xs font-medium tracking-wide text-muted-foreground uppercase">
                      Reference fix
                    </h3>
                    <CodeBlock code={dataset.correctedReferenceCode} />
                  </div>
                </div>
              </div>
            )}
          </li>
        );
      })}
    </ol>
  );
}

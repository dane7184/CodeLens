import { Check, Loader2 } from "lucide-react";

import type { AnalysisDetail, AnalysisStage } from "@/lib/api/types";
import { cn } from "@/lib/utils";

const STEPS: { stage: AnalysisStage; label: string; detail: string }[] = [
  { stage: "QUEUED", label: "Queued", detail: "Waiting for a free worker." },
  { stage: "VALIDATING", label: "Validating", detail: "Checking the code and the selected language." },
  { stage: "STATIC_ANALYSIS", label: "Static analysis", detail: "Running rule-based tools. The code is parsed, not executed." },
  { stage: "AI_ANALYSIS", label: "AI analysis", detail: "The model is reading the code. This is usually the longest step." },
  { stage: "MERGING", label: "Merging results", detail: "Combining findings and removing duplicates." },
];

/** Live progress for a running analysis, driven by the stage the server reports. */
export function ProgressPanel({ analysis }: { analysis: Pick<AnalysisDetail, "stage" | "mode"> }) {
  // Explain-only analyses skip static analysis entirely.
  const steps = analysis.mode === "EXPLAIN" ? STEPS.filter((step) => step.stage !== "STATIC_ANALYSIS") : STEPS;
  const currentIndex = Math.max(0, steps.findIndex((step) => step.stage === analysis.stage));
  const current = steps[currentIndex];

  return (
    <section className="rounded-xl border bg-card p-5" aria-labelledby="progress-title">
      <div className="flex items-center gap-2.5">
        <Loader2 className="size-4 animate-spin text-primary" aria-hidden="true" />
        <h2 id="progress-title" className="font-medium">
          Analyzing your code
        </h2>
      </div>
      <p className="mt-1 text-sm text-muted-foreground" role="status" aria-live="polite">
        {current.label}: {current.detail}
      </p>

      <ol className="mt-5 grid gap-3 sm:grid-cols-5 sm:gap-2">
        {steps.map((step, index) => {
          const done = index < currentIndex;
          const active = index === currentIndex;
          return (
            <li
              key={step.stage}
              aria-current={active ? "step" : undefined}
              className={cn(
                "flex items-center gap-2 border-l-2 pl-3 text-sm sm:border-t-2 sm:border-l-0 sm:pt-2.5 sm:pl-0",
                done && "border-primary/60 text-muted-foreground",
                active && "border-primary font-medium text-foreground",
                !done && !active && "border-border text-muted-foreground/70",
              )}
            >
              {done && <Check className="size-3.5 text-primary" aria-hidden="true" />}
              {step.label}
              {done && <span className="sr-only">(done)</span>}
            </li>
          );
        })}
      </ol>
    </section>
  );
}

import { BookOpenText } from "lucide-react";

import { EmptyState } from "@/components/shared/states";
import type { AnalysisDetail } from "@/lib/api/types";

function Block({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="rounded-lg border bg-card p-4">
      <h3 className="text-sm font-medium">{title}</h3>
      <div className="mt-3">{children}</div>
    </section>
  );
}

export function ExplanationTab({ analysis }: { analysis: AnalysisDetail }) {
  const { explanation } = analysis;
  const isEmpty =
    !analysis.summary &&
    !explanation.purpose &&
    explanation.executionFlow.length === 0 &&
    explanation.components.length === 0;

  if (isEmpty) {
    return (
      <EmptyState
        icon={BookOpenText}
        title="No explanation available"
        description="The analysis did not return an explanation for this code."
      />
    );
  }

  return (
    <div className="grid gap-4">
      <Block title="Summary">
        <p className="text-sm leading-relaxed">{analysis.summary}</p>
      </Block>

      {explanation.purpose && (
        <Block title="Purpose">
          <p className="text-sm leading-relaxed">{explanation.purpose}</p>
        </Block>
      )}

      {explanation.executionFlow.length > 0 && (
        <Block title="Execution flow">
          <ol className="grid gap-3">
            {explanation.executionFlow.map((step) => (
              <li key={step.step} className="flex gap-3 text-sm leading-relaxed">
                <span className="mt-0.5 font-mono text-xs text-primary tabular-nums">
                  {String(step.step).padStart(2, "0")}
                </span>
                <span>{step.description}</span>
              </li>
            ))}
          </ol>
        </Block>
      )}

      {explanation.components.length > 0 && (
        <Block title="Functions, classes and other components">
          <dl className="grid gap-3">
            {explanation.components.map((component) => (
              <div key={component.name} className="grid gap-1 sm:grid-cols-[minmax(0,14rem)_1fr] sm:gap-4">
                <dt className="font-mono text-[13px] break-words text-primary">{component.name}</dt>
                <dd className="text-sm leading-relaxed">{component.description}</dd>
              </div>
            ))}
          </dl>
        </Block>
      )}

      {explanation.recommendations.length > 0 && (
        <Block title="Recommendations">
          <ul className="grid list-disc gap-2 pl-5 text-sm leading-relaxed marker:text-muted-foreground">
            {explanation.recommendations.map((recommendation) => (
              <li key={recommendation}>{recommendation}</li>
            ))}
          </ul>
        </Block>
      )}
    </div>
  );
}

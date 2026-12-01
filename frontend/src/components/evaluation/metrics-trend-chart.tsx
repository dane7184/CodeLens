"use client";

import { CartesianGrid, Line, LineChart, XAxis, YAxis } from "recharts";

import {
  ChartContainer,
  ChartLegend,
  ChartLegendContent,
  ChartTooltip,
  ChartTooltipContent,
  type ChartConfig,
} from "@/components/ui/chart";
import type { EvaluationRun } from "@/lib/api/evaluations";
import { formatDateTime, formatPercent } from "@/lib/format";

// Series colors are assigned in a fixed order and keep their meaning everywhere.
const config = {
  detectionRate: { label: "Detection rate", color: "var(--chart-1)" },
  precision: { label: "Precision", color: "var(--chart-2)" },
  f1Score: { label: "F1 score", color: "var(--chart-3)" },
} satisfies ChartConfig;

const SERIES = ["detectionRate", "precision", "f1Score"] as const;

/** The three ratios share one 0–100% axis, so they can be read against each other. */
export function MetricsTrendChart({ runs }: { runs: EvaluationRun[] }) {
  const completed = runs
    .filter((run) => run.status === "COMPLETED")
    .slice()
    .reverse()
    .map((run, index) => ({
      index: index + 1,
      label: formatDateTime(run.createdAt),
      model: run.demoProvider ? "demo analyzer" : (run.llmModel ?? "unknown model"),
      detectionRate: run.detectionRate,
      precision: run.precision,
      f1Score: run.f1Score,
    }));

  if (completed.length === 0) {
    return <p className="text-sm text-muted-foreground">No completed runs yet.</p>;
  }

  return (
    <>
      <ChartContainer config={config} className="aspect-auto h-64 w-full" aria-hidden="true">
        <LineChart data={completed} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
          <CartesianGrid vertical={false} strokeDasharray="0" />
          <XAxis
            dataKey="index"
            tickLine={false}
            axisLine={false}
            tickMargin={8}
            allowDecimals={false}
            tickFormatter={(value) => `Run ${value}`}
            padding={{ left: 24, right: 24 }}
          />
          <YAxis
            width={44}
            tickLine={false}
            axisLine={false}
            domain={[0, 1]}
            ticks={[0, 0.25, 0.5, 0.75, 1]}
            tickFormatter={(value) => formatPercent(Number(value))}
          />
          <ChartTooltip
            content={
              <ChartTooltipContent
                labelFormatter={(_, payload) => {
                  const point = payload?.[0]?.payload as (typeof completed)[number] | undefined;
                  return point ? `${point.label} · ${point.model}` : "";
                }}
                formatter={(value, name) => (
                  <div className="flex w-full items-center justify-between gap-4">
                    <span className="flex items-center gap-1.5 text-muted-foreground">
                      <span
                        className="size-2.5 rounded-[2px]"
                        style={{ background: `var(--color-${String(name)})` }}
                      />
                      {config[name as keyof typeof config]?.label ?? String(name)}
                    </span>
                    <span className="font-mono font-medium tabular-nums">
                      {formatPercent(value == null ? null : Number(value), 1)}
                    </span>
                  </div>
                )}
              />
            }
          />
          <ChartLegend content={<ChartLegendContent />} />
          {SERIES.map((key) => (
            <Line
              key={key}
              dataKey={key}
              type="linear"
              stroke={`var(--color-${key})`}
              strokeWidth={2}
              dot={{ r: 5, strokeWidth: 2, stroke: "var(--card)", fill: `var(--color-${key})` }}
              activeDot={{ r: 6 }}
              connectNulls={false}
              isAnimationActive={false}
            />
          ))}
        </LineChart>
      </ChartContainer>

      <table className="sr-only">
        <caption>Evaluation metrics by run</caption>
        <thead>
          <tr>
            <th scope="col">Run</th>
            <th scope="col">Model</th>
            <th scope="col">Detection rate</th>
            <th scope="col">Precision</th>
            <th scope="col">F1 score</th>
          </tr>
        </thead>
        <tbody>
          {completed.map((run) => (
            <tr key={run.index}>
              <th scope="row">{run.label}</th>
              <td>{run.model}</td>
              <td>{formatPercent(run.detectionRate, 1)}</td>
              <td>{formatPercent(run.precision, 1)}</td>
              <td>{formatPercent(run.f1Score, 1)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}

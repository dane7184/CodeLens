"use client";

import { Bar, BarChart, CartesianGrid, XAxis, YAxis } from "recharts";

import {
  ChartContainer,
  ChartTooltip,
  ChartTooltipContent,
  type ChartConfig,
} from "@/components/ui/chart";
import { formatDay } from "@/lib/format";

const config = {
  count: { label: "Analyses", color: "var(--chart-1)" },
} satisfies ChartConfig;

/**
 * Analyses per day. One series, so the panel title names it and there is no
 * legend. A hidden table carries the same numbers for screen readers.
 */
export function ActivityChart({ activity }: { activity: { date: string; count: number }[] }) {
  // A floor on the axis keeps one analysis from filling the whole chart.
  const max = Math.max(4, ...activity.map((day) => day.count));

  return (
    <>
      <ChartContainer config={config} className="aspect-auto h-56 w-full" aria-hidden="true">
        <BarChart data={activity} margin={{ top: 8, right: 4, bottom: 0, left: 0 }} barCategoryGap={2}>
          <CartesianGrid vertical={false} strokeDasharray="0" />
          <XAxis
            dataKey="date"
            tickLine={false}
            axisLine={false}
            tickMargin={8}
            minTickGap={36}
            tickFormatter={formatDay}
          />
          <YAxis
            width={28}
            tickLine={false}
            axisLine={false}
            allowDecimals={false}
            domain={[0, max]}
            tickCount={5}
          />
          <ChartTooltip
            cursor={{ fill: "var(--muted)", opacity: 0.5 }}
            content={<ChartTooltipContent labelFormatter={(value) => formatDay(String(value))} />}
          />
          <Bar dataKey="count" fill="var(--color-count)" radius={[4, 4, 0, 0]} maxBarSize={24} />
        </BarChart>
      </ChartContainer>

      <table className="sr-only">
        <caption>Analyses per day</caption>
        <thead>
          <tr>
            <th scope="col">Date</th>
            <th scope="col">Analyses</th>
          </tr>
        </thead>
        <tbody>
          {activity.map((day) => (
            <tr key={day.date}>
              <th scope="row">{formatDay(day.date)}</th>
              <td>{day.count}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}

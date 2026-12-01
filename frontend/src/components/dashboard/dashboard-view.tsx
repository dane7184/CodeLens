"use client";

import { useQuery } from "@tanstack/react-query";
import { ArrowRight, ScanSearch } from "lucide-react";
import Link from "next/link";

import { SEVERITY_STYLES } from "@/components/analysis/badges";
import { SeveritySummary } from "@/components/analysis/severity-summary";
import { ActivityChart } from "@/components/dashboard/activity-chart";
import { PageContainer, PageHeader } from "@/components/layout/page-header";
import { EmptyState, ErrorState } from "@/components/shared/states";
import { buttonVariants } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { analysesApi, queryKeys } from "@/lib/api/analyses";
import type { AnalysisStats } from "@/lib/api/types";
import { LANGUAGE_META, MODE_META, SEVERITIES, SEVERITY_LABELS } from "@/lib/constants";
import { formatRelative, pluralize } from "@/lib/format";
import { cn } from "@/lib/utils";

const ACTIVITY_DAYS = 30;
const RECENT_FILTERS = { page: 0, size: 5 } as const;

function StatTile({ label, value, tone }: { label: string; value: number; tone?: string }) {
  return (
    <div className="rounded-xl border bg-card p-5">
      <p className="text-sm text-muted-foreground">{label}</p>
      <p className={cn("mt-2 text-3xl font-semibold tracking-tight tabular-nums", value > 0 && tone)}>
        {value.toLocaleString()}
      </p>
    </div>
  );
}

function Panel({
  title,
  description,
  action,
  children,
  className,
}: {
  title: string;
  description?: string;
  action?: React.ReactNode;
  children: React.ReactNode;
  className?: string;
}) {
  return (
    <section className={cn("rounded-xl border bg-card p-5", className)}>
      <div className="flex items-start justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold tracking-tight">{title}</h2>
          {description && <p className="mt-0.5 text-sm text-muted-foreground">{description}</p>}
        </div>
        {action}
      </div>
      <div className="mt-4">{children}</div>
    </section>
  );
}

/** Labelled horizontal bars: the name and count are text, the bar shows proportion. */
function BarList({ rows }: { rows: { key: string; label: string; count: number; barClass: string }[] }) {
  const max = Math.max(1, ...rows.map((row) => row.count));
  return (
    <ul className="grid gap-3">
      {rows.map((row) => (
        <li key={row.key}>
          <div className="flex items-baseline justify-between gap-3 text-sm">
            <span>{row.label}</span>
            <span className="tabular-nums text-muted-foreground">{row.count.toLocaleString()}</span>
          </div>
          <div className="mt-2 h-2 rounded-full bg-muted" aria-hidden="true">
            <div
              className={cn("h-full rounded-full", row.barClass)}
              style={{ width: row.count === 0 ? 0 : `${Math.max(2, (row.count / max) * 100)}%` }}
            />
          </div>
        </li>
      ))}
    </ul>
  );
}

function DashboardSkeleton() {
  return (
    <div className="grid gap-4" aria-label="Loading dashboard" role="status">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {Array.from({ length: 4 }, (_, index) => (
          <Skeleton key={index} className="h-24" />
        ))}
      </div>
      <Skeleton className="h-72" />
      <div className="grid gap-4 lg:grid-cols-2">
        <Skeleton className="h-52" />
        <Skeleton className="h-52" />
      </div>
    </div>
  );
}

function DashboardContent({ stats }: { stats: AnalysisStats }) {
  const recent = useQuery({
    queryKey: queryKeys.analyses(RECENT_FILTERS),
    queryFn: ({ signal }) => analysesApi.list(RECENT_FILTERS, signal),
  });

  const activityTotal = stats.activity.reduce((sum, day) => sum + day.count, 0);

  return (
    <div className="grid gap-4">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile label="Total analyses" value={stats.totalAnalyses} />
        <StatTile label="Potential issues found" value={stats.totalIssues} />
        <StatTile label="Critical issues" value={stats.criticalIssues} tone={SEVERITY_STYLES.CRITICAL.text} />
        <StatTile label="High-severity issues" value={stats.highIssues} tone={SEVERITY_STYLES.HIGH.text} />
      </div>

      <Panel
        title="Analysis activity"
        description={`${pluralize(activityTotal, "analysis", "analyses")} in the last ${ACTIVITY_DAYS} days`}
      >
        <ActivityChart activity={stats.activity} />
      </Panel>

      <div className="grid gap-4 lg:grid-cols-2">
        <Panel title="Languages" description="Analyses by programming language">
          <BarList
            rows={stats.languages.map((entry) => ({
              key: entry.language,
              label: LANGUAGE_META[entry.language].label,
              count: entry.count,
              barClass: "bg-chart-1",
            }))}
          />
        </Panel>

        <Panel title="Issues by severity" description="Across all of your analyses">
          {stats.totalIssues === 0 ? (
            <p className="text-sm text-muted-foreground">No potential issues have been reported yet.</p>
          ) : (
            <BarList
              rows={SEVERITIES.map((severity) => ({
                key: severity,
                label: SEVERITY_LABELS[severity],
                count: stats.severityCounts[severity] ?? 0,
                barClass: SEVERITY_STYLES[severity].dot,
              }))}
            />
          )}
        </Panel>
      </div>

      <Panel
        title="Recent analyses"
        action={
          <Link href="/history" className={buttonVariants({ variant: "ghost", size: "xs" })}>
            View history
            <ArrowRight data-icon="inline-end" aria-hidden="true" />
          </Link>
        }
      >
        {recent.isPending ? (
          <div className="grid gap-2">
            <Skeleton className="h-10" />
            <Skeleton className="h-10" />
            <Skeleton className="h-10" />
          </div>
        ) : recent.isError ? (
          <ErrorState
            title="Recent analyses could not be loaded"
            error={recent.error}
            onRetry={() => void recent.refetch()}
            className="py-6"
          />
        ) : (
          <ul className="divide-y">
            {recent.data.items.map((analysis) => (
              <li key={analysis.id} className="relative flex flex-wrap items-center justify-between gap-x-4 gap-y-1 py-2.5 first:pt-0 last:pb-0">
                <div className="min-w-0">
                  <Link
                    href={`/analyses/${analysis.id}`}
                    className="block truncate text-sm font-medium outline-none after:absolute after:inset-0 hover:underline focus-visible:underline"
                  >
                    {analysis.title}
                  </Link>
                  <p className="text-xs text-muted-foreground">
                    {LANGUAGE_META[analysis.language].label} · {MODE_META[analysis.mode].label} ·{" "}
                    {formatRelative(analysis.createdAt)}
                  </p>
                </div>
                {analysis.status === "COMPLETED" && analysis.mode !== "EXPLAIN" ? (
                  <SeveritySummary counts={analysis.severityCounts} total={analysis.issueCount} />
                ) : (
                  <span className="text-sm text-muted-foreground">
                    {analysis.status === "FAILED"
                      ? "Failed"
                      : analysis.status === "COMPLETED"
                        ? "Explanation only"
                        : "In progress"}
                  </span>
                )}
              </li>
            ))}
          </ul>
        )}
      </Panel>
    </div>
  );
}

export function DashboardView() {
  const stats = useQuery({
    queryKey: queryKeys.stats(ACTIVITY_DAYS),
    queryFn: ({ signal }) => analysesApi.stats(ACTIVITY_DAYS, signal),
  });

  return (
    <PageContainer>
      <PageHeader
        title="Dashboard"
        description="A summary of your own analyses."
        actions={
          <Link href="/analyze" className={buttonVariants({ size: "sm" })}>
            <ScanSearch aria-hidden="true" />
            New analysis
          </Link>
        }
      />

      {stats.isPending ? (
        <DashboardSkeleton />
      ) : stats.isError ? (
        <div className="rounded-lg border">
          <ErrorState
            title="The dashboard could not be loaded"
            error={stats.error}
            onRetry={() => void stats.refetch()}
          />
        </div>
      ) : stats.data.totalAnalyses === 0 ? (
        <div className="rounded-lg border border-dashed">
          <EmptyState
            icon={ScanSearch}
            title="Nothing to show yet"
            description="Run your first analysis and your totals, activity and recent results will appear here."
            action={
              <Link href="/analyze" className={buttonVariants({ size: "sm" })}>
                Analyze your code
              </Link>
            }
          />
        </div>
      ) : (
        <DashboardContent stats={stats.data} />
      )}
    </PageContainer>
  );
}

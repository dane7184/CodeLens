"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ChevronLeft, ChevronRight, History, Loader2, Search, SearchX, Trash2, X } from "lucide-react";
import Link from "next/link";
import { useId, useState } from "react";
import { toast } from "sonner";

import { SeveritySummary } from "@/components/analysis/severity-summary";
import { PageContainer, PageHeader } from "@/components/layout/page-header";
import { EmptyState, ErrorState } from "@/components/shared/states";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Skeleton } from "@/components/ui/skeleton";
import { useDebouncedValue } from "@/hooks/use-debounced-value";
import { analysesApi, queryKeys, type HistoryFilters } from "@/lib/api/analyses";
import { errorMessage } from "@/lib/api/client";
import type { AnalysisSummary } from "@/lib/api/types";
import { LANGUAGES, LANGUAGE_META, MODE_META, type Language } from "@/lib/constants";
import { formatDateTime, formatRelative, pluralize } from "@/lib/format";

const PAGE_SIZE = 10;
const ALL = "ALL";
const languageItems = [
  { value: ALL, label: "All languages" },
  ...LANGUAGES.map((language) => ({ value: language, label: LANGUAGE_META[language].label })),
];

function StatusNote({ analysis }: { analysis: AnalysisSummary }) {
  if (analysis.status === "FAILED") return <span className="text-sm text-destructive">Failed</span>;
  if (analysis.status !== "COMPLETED") {
    return (
      <span className="inline-flex items-center gap-1.5 text-sm text-muted-foreground">
        <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
        In progress
      </span>
    );
  }
  if (analysis.mode === "EXPLAIN") {
    return <span className="text-sm text-muted-foreground">Explanation only</span>;
  }
  return <SeveritySummary counts={analysis.severityCounts} total={analysis.issueCount} />;
}

export function HistoryView() {
  const id = useId();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState("");
  const [language, setLanguage] = useState<Language | typeof ALL>(ALL);
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [page, setPage] = useState(0);
  const [pendingDelete, setPendingDelete] = useState<AnalysisSummary | null>(null);

  const debouncedSearch = useDebouncedValue(search.trim(), 300);
  const invalidRange = from !== "" && to !== "" && from > to;
  const filters: HistoryFilters = {
    q: debouncedSearch || undefined,
    language: language === ALL ? undefined : language,
    from: from || undefined,
    to: to || undefined,
    page,
    size: PAGE_SIZE,
  };
  const hasFilters = search !== "" || language !== ALL || from !== "" || to !== "";

  const query = useQuery({
    queryKey: queryKeys.analyses(filters),
    queryFn: ({ signal }) => analysesApi.list(filters, signal),
    placeholderData: keepPreviousData,
    enabled: !invalidRange,
  });

  const remove = useMutation({
    mutationFn: (analysisId: string) => analysesApi.remove(analysisId),
    onSuccess: async (_, analysisId) => {
      queryClient.removeQueries({ queryKey: queryKeys.analysis(analysisId) });
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: queryKeys.analysesRoot }),
        queryClient.invalidateQueries({ queryKey: queryKeys.statsRoot }),
      ]);
      toast.success("Analysis deleted");
      setPendingDelete(null);
      // Deleting the only row on a later page would otherwise leave an empty page.
      if (query.data && query.data.items.length === 1 && page > 0) setPage(page - 1);
    },
    onError: (error) => toast.error(errorMessage(error)),
  });

  const resetPageAnd = <T,>(setter: (value: T) => void) => (value: T) => {
    setter(value);
    setPage(0);
  };

  const clearFilters = () => {
    setSearch("");
    setLanguage(ALL);
    setFrom("");
    setTo("");
    setPage(0);
  };

  const data = query.data;

  return (
    <PageContainer>
      <PageHeader
        title="History"
        description="Every analysis you have run. Only you can see these."
        actions={
          <Link href="/analyze" className={buttonVariants({ size: "sm" })}>
            New analysis
          </Link>
        }
      />

      <form
        role="search"
        className="grid gap-3 rounded-lg border bg-card p-3 sm:grid-cols-2 lg:grid-cols-[minmax(0,1fr)_11rem_10rem_10rem_auto] lg:items-end"
        onSubmit={(event) => event.preventDefault()}
      >
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-search`}>Search</Label>
          <div className="relative">
            <Search
              className="pointer-events-none absolute top-1/2 left-2.5 size-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              id={`${id}-search`}
              type="search"
              placeholder="Title or code"
              value={search}
              onChange={(event) => resetPageAnd(setSearch)(event.target.value)}
              className="pl-8"
            />
          </div>
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-language`}>Language</Label>
          <Select
            items={languageItems}
            value={language}
            onValueChange={(value) => resetPageAnd(setLanguage)(value as Language | typeof ALL)}
          >
            <SelectTrigger id={`${id}-language`} className="w-full">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {languageItems.map((item) => (
                <SelectItem key={item.value} value={item.value}>
                  {item.label}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-from`}>From</Label>
          <Input
            id={`${id}-from`}
            type="date"
            value={from}
            max={to || undefined}
            aria-invalid={invalidRange || undefined}
            onChange={(event) => resetPageAnd(setFrom)(event.target.value)}
          />
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-to`}>To</Label>
          <Input
            id={`${id}-to`}
            type="date"
            value={to}
            min={from || undefined}
            aria-invalid={invalidRange || undefined}
            onChange={(event) => resetPageAnd(setTo)(event.target.value)}
          />
        </div>
        <Button type="button" variant="ghost" disabled={!hasFilters} onClick={clearFilters}>
          <X aria-hidden="true" />
          Clear
        </Button>
        {invalidRange && (
          <p role="alert" className="text-xs text-destructive sm:col-span-2 lg:col-span-5">
            The start date must not be after the end date.
          </p>
        )}
      </form>

      <section aria-label="Analyses" aria-busy={query.isFetching}>
        {invalidRange ? null : query.isPending ? (
          <ul className="grid gap-2" aria-label="Loading analyses">
            {Array.from({ length: 5 }, (_, index) => (
              <li key={index} className="rounded-lg border bg-card p-4">
                <Skeleton className="h-4 w-1/3" />
                <Skeleton className="mt-3 h-3 w-2/3" />
              </li>
            ))}
          </ul>
        ) : query.isError ? (
          <div className="rounded-lg border">
            <ErrorState
              title="Your history could not be loaded"
              error={query.error}
              onRetry={() => void query.refetch()}
            />
          </div>
        ) : !data || data.items.length === 0 ? (
          <div className="rounded-lg border border-dashed">
            {hasFilters ? (
              <EmptyState
                icon={SearchX}
                title="No analyses match these filters"
                description="Try a different search term or a wider date range."
                action={
                  <Button variant="outline" size="sm" onClick={clearFilters}>
                    Clear filters
                  </Button>
                }
              />
            ) : (
              <EmptyState
                icon={History}
                title="No analyses yet"
                description="Analyses you run are saved here automatically."
                action={
                  <Link href="/analyze" className={buttonVariants({ size: "sm" })}>
                    Analyze your code
                  </Link>
                }
              />
            )}
          </div>
        ) : (
          <>
            <ul className="grid gap-2">
              {data.items.map((analysis) => (
                <li
                  key={analysis.id}
                  className="group relative flex items-start gap-3 rounded-lg border bg-card p-4 transition-colors focus-within:border-ring hover:border-foreground/20"
                >
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
                      <Link
                        href={`/analyses/${analysis.id}`}
                        className="truncate font-medium outline-none after:absolute after:inset-0 after:rounded-lg"
                      >
                        {analysis.title}
                      </Link>
                      <span className="text-xs text-muted-foreground">
                        {LANGUAGE_META[analysis.language].label} · {MODE_META[analysis.mode].label}
                      </span>
                    </div>
                    {analysis.summary && (
                      <p className="mt-1.5 line-clamp-2 text-sm text-muted-foreground">{analysis.summary}</p>
                    )}
                    <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2">
                      <StatusNote analysis={analysis} />
                      <time
                        dateTime={analysis.createdAt}
                        title={formatDateTime(analysis.createdAt)}
                        className="text-xs text-muted-foreground"
                      >
                        {formatRelative(analysis.createdAt)}
                      </time>
                    </div>
                  </div>
                  <Button
                    variant="ghost"
                    size="icon-sm"
                    className="relative z-10 text-muted-foreground hover:text-destructive"
                    aria-label={`Delete ${analysis.title}`}
                    onClick={() => setPendingDelete(analysis)}
                  >
                    <Trash2 aria-hidden="true" />
                  </Button>
                </li>
              ))}
            </ul>

            <nav className="mt-4 flex items-center justify-between gap-3" aria-label="Pagination">
              <p className="text-sm text-muted-foreground">
                {pluralize(data.totalItems, "analysis", "analyses")}
                {data.totalPages > 1 && ` · Page ${data.page + 1} of ${data.totalPages}`}
              </p>
              {data.totalPages > 1 && (
                <div className="flex items-center gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={data.page === 0 || query.isFetching}
                    onClick={() => setPage(data.page - 1)}
                  >
                    <ChevronLeft aria-hidden="true" />
                    Previous
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={data.page + 1 >= data.totalPages || query.isFetching}
                    onClick={() => setPage(data.page + 1)}
                  >
                    Next
                    <ChevronRight data-icon="inline-end" aria-hidden="true" />
                  </Button>
                </div>
              )}
            </nav>
          </>
        )}
      </section>

      <AlertDialog
        open={pendingDelete !== null}
        onOpenChange={(open) => {
          if (!open && !remove.isPending) setPendingDelete(null);
        }}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Delete this analysis?</AlertDialogTitle>
            <AlertDialogDescription>
              “{pendingDelete?.title}” and its findings will be removed permanently. This cannot be
              undone.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={remove.isPending}>Cancel</AlertDialogCancel>
            <AlertDialogAction
              variant="destructive"
              disabled={remove.isPending}
              onClick={() => pendingDelete && remove.mutate(pendingDelete.id)}
            >
              {remove.isPending && <Loader2 className="animate-spin" aria-hidden="true" />}
              Delete analysis
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </PageContainer>
  );
}

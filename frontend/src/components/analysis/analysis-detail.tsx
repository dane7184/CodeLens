"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, Loader2, Trash2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useRef, useState } from "react";
import { toast } from "sonner";

import { CodeEditor, type CodeEditorHandle } from "@/components/analysis/code-editor";
import { ProgressPanel } from "@/components/analysis/progress-panel";
import { AnalysisResults } from "@/components/analysis/results/analysis-results";
import { PageContainer } from "@/components/layout/page-header";
import { CopyButton, ErrorState } from "@/components/shared/states";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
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
import { Skeleton } from "@/components/ui/skeleton";
import { isFinished, useAnalysis } from "@/hooks/use-analysis";
import { analysesApi, queryKeys } from "@/lib/api/analyses";
import { ApiError, errorMessage } from "@/lib/api/client";
import { LANGUAGE_META, MODE_META } from "@/lib/constants";
import { formatDateTime } from "@/lib/format";

export function AnalysisDetailSkeleton() {
  return (
    <PageContainer>
      <div className="grid gap-2">
        <Skeleton className="h-4 w-24" />
        <Skeleton className="h-7 w-72" />
      </div>
      <Skeleton className="h-72 w-full" />
      <Skeleton className="h-48 w-full" />
    </PageContainer>
  );
}

export function AnalysisDetail({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const queryClient = useQueryClient();
  const editorRef = useRef<CodeEditorHandle>(null);
  const sourceRef = useRef<HTMLElement>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);

  const query = useAnalysis(id);
  const analysis = query.data;

  const remove = useMutation({
    mutationFn: () => analysesApi.remove(id),
    onSuccess: async () => {
      queryClient.removeQueries({ queryKey: queryKeys.analysis(id) });
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: queryKeys.analysesRoot }),
        queryClient.invalidateQueries({ queryKey: queryKeys.statsRoot }),
      ]);
      toast.success("Analysis deleted");
      router.replace("/history");
    },
    onError: (error) => toast.error(errorMessage(error)),
  });

  if (query.isPending) return <AnalysisDetailSkeleton />;

  if (query.isError || !analysis) {
    const notFound = query.error instanceof ApiError && query.error.status === 404;
    return (
      <PageContainer>
        <div className="rounded-lg border">
          <ErrorState
            title={notFound ? "Analysis not found" : "The analysis could not be loaded"}
            error={
              notFound
                ? new ApiError(404, "NOT_FOUND", "It may have been deleted, or the link is incorrect.")
                : query.error
            }
            onRetry={notFound ? undefined : () => void query.refetch()}
          />
        </div>
      </PageContainer>
    );
  }

  const lineCount = analysis.sourceCode.split("\n").length;
  const editorHeight = Math.min(480, Math.max(160, lineCount * 20 + 28));

  const showLines = (startLine: number, endLine: number) => {
    sourceRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" });
    editorRef.current?.revealLines(startLine, endLine);
  };

  return (
    <PageContainer>
      <div>
        <Link
          href="/history"
          className="inline-flex items-center gap-1 text-sm text-muted-foreground hover:text-foreground"
        >
          <ArrowLeft className="size-3.5" aria-hidden="true" />
          History
        </Link>
        <div className="mt-2 flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <h1 className="truncate text-xl font-semibold tracking-tight">{analysis.title}</h1>
            <p className="mt-1 text-sm text-muted-foreground">
              {LANGUAGE_META[analysis.language].label} · {MODE_META[analysis.mode].label} ·{" "}
              {formatDateTime(analysis.createdAt)}
            </p>
          </div>
          <div className="flex shrink-0 items-center gap-2">
            <Link href="/analyze" className={buttonVariants({ variant: "outline", size: "sm" })}>
              New analysis
            </Link>
            <Button variant="destructive" size="sm" onClick={() => setConfirmDelete(true)}>
              <Trash2 aria-hidden="true" />
              Delete
            </Button>
          </div>
        </div>
      </div>

      <section ref={sourceRef} className="scroll-mt-20 overflow-hidden rounded-xl border bg-card" aria-label="Submitted code">
        <div className="flex items-center justify-between gap-2 border-b px-3 py-2">
          <h2 className="text-sm font-medium">Submitted code</h2>
          <CopyButton text={analysis.sourceCode} size="xs" variant="ghost" label="Copy original" />
        </div>
        <div style={{ height: editorHeight }}>
          <CodeEditor
            ref={editorRef}
            value={analysis.sourceCode}
            language={analysis.language}
            readOnly
            issues={analysis.status === "COMPLETED" ? analysis.issues : undefined}
            ariaLabel="Submitted source code, read only"
          />
        </div>
      </section>

      {!isFinished(analysis) ? (
        <ProgressPanel analysis={analysis} />
      ) : analysis.status === "FAILED" ? (
        <Alert variant="destructive">
          <AlertTitle>The analysis failed</AlertTitle>
          <AlertDescription>
            {analysis.errorMessage ?? "The analysis could not be completed."}
          </AlertDescription>
        </Alert>
      ) : (
        <AnalysisResults analysis={analysis} onShowLines={showLines} />
      )}

      <AlertDialog open={confirmDelete} onOpenChange={setConfirmDelete}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>Delete this analysis?</AlertDialogTitle>
            <AlertDialogDescription>
              The saved code and its findings will be removed permanently. This cannot be undone.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={remove.isPending}>Cancel</AlertDialogCancel>
            <AlertDialogAction
              variant="destructive"
              disabled={remove.isPending}
              onClick={() => remove.mutate()}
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

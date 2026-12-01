"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Eraser, ExternalLink, FileCode2, ScanSearch, Upload } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { toast } from "sonner";

import { CodeEditor, type CodeEditorHandle } from "@/components/analysis/code-editor";
import { ConfigPanel } from "@/components/analysis/config-panel";
import { ProgressPanel } from "@/components/analysis/progress-panel";
import { AnalysisResults } from "@/components/analysis/results/analysis-results";
import { SAMPLES } from "@/components/analysis/samples";
import { PageContainer, PageHeader } from "@/components/layout/page-header";
import { EmptyState, ErrorState } from "@/components/shared/states";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button, buttonVariants } from "@/components/ui/button";
import { isFinished, useAnalysis } from "@/hooks/use-analysis";
import { analysesApi, queryKeys, systemApi } from "@/lib/api/analyses";
import { errorMessage } from "@/lib/api/client";
import {
  MAX_SOURCE_CHARS,
  type AnalysisDepth,
  type AnalysisMode,
  type Language,
} from "@/lib/constants";
import { ACCEPTED_EXTENSIONS, analysisRequestSchema, checkUpload } from "@/lib/schemas/analysis";
import { cn } from "@/lib/utils";

const DEFAULT_LANGUAGE: Language = "JAVA";
const DEFAULT_MODE: AnalysisMode = "FULL";
const DEFAULT_DEPTH: AnalysisDepth = "STANDARD";

export function Workspace() {
  const queryClient = useQueryClient();
  const editorRef = useRef<CodeEditorHandle>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);
  const resultsRef = useRef<HTMLDivElement>(null);

  const [code, setCode] = useState("");
  const [fileName, setFileName] = useState<string | null>(null);
  const [language, setLanguage] = useState<Language>(DEFAULT_LANGUAGE);
  const [mode, setMode] = useState<AnalysisMode>(DEFAULT_MODE);
  const [depth, setDepth] = useState<AnalysisDepth>(DEFAULT_DEPTH);
  const [inputError, setInputError] = useState<string | null>(null);
  const [activeId, setActiveId] = useState<string | null>(null);

  const health = useQuery({
    queryKey: queryKeys.health,
    queryFn: ({ signal }) => systemApi.health(signal),
    staleTime: 60_000,
  });

  const analysis = useAnalysis(activeId);
  const current = analysis.data;
  const finished = isFinished(current);

  const submit = useMutation({
    mutationFn: analysesApi.create,
    onSuccess: (created) => {
      queryClient.setQueryData(queryKeys.analysis(created.id), created);
      setActiveId(created.id);
      requestAnimationFrame(() =>
        resultsRef.current?.scrollIntoView({ behavior: "smooth", block: "nearest" }),
      );
    },
  });

  // Once a run finishes, the history list and dashboard figures are out of date.
  useEffect(() => {
    if (finished) {
      void queryClient.invalidateQueries({ queryKey: queryKeys.analysesRoot });
      void queryClient.invalidateQueries({ queryKey: queryKeys.statsRoot });
    }
  }, [finished, queryClient]);

  const busy = submit.isPending || (activeId !== null && !finished && !analysis.isError);
  const overLimit = code.length > MAX_SOURCE_CHARS;
  // Line markers only make sense while the editor still shows the analyzed code.
  const editorMatchesResult = current?.status === "COMPLETED" && current.sourceCode === code.replace(/\r\n?/g, "\n");

  const replaceCode = (next: string, nextFileName: string | null, nextLanguage?: Language) => {
    const previous = { code, fileName, language };
    setCode(next);
    setFileName(nextFileName);
    if (nextLanguage) setLanguage(nextLanguage);
    setInputError(null);
    if (previous.code.trim().length > 0 && previous.code !== next) {
      toast("Editor content replaced", {
        action: {
          label: "Undo",
          onClick: () => {
            setCode(previous.code);
            setFileName(previous.fileName);
            setLanguage(previous.language);
          },
        },
      });
    }
  };

  const handleFile = async (file: File | undefined) => {
    if (!file) return;
    const check = checkUpload(file);
    if (!check.ok) {
      setInputError(check.message);
      return;
    }
    try {
      const text = await file.text();
      if (text.includes("\u0000")) {
        setInputError("The file does not look like source code text.");
        return;
      }
      replaceCode(text, file.name, check.language);
    } catch {
      setInputError("The file could not be read.");
    }
  };

  const handleSubmit = () => {
    const parsed = analysisRequestSchema.safeParse({
      sourceCode: code,
      language,
      mode,
      depth,
      title: fileName ?? undefined,
    });
    if (!parsed.success) {
      setInputError(parsed.error.issues[0]?.message ?? "Check the input and try again.");
      return;
    }
    setInputError(null);
    submit.mutate(parsed.data);
  };

  const handleReset = () => {
    replaceCode("", null);
    setLanguage(DEFAULT_LANGUAGE);
    setMode(DEFAULT_MODE);
    setDepth(DEFAULT_DEPTH);
    setActiveId(null);
    submit.reset();
  };

  const showLines = (startLine: number, endLine: number) => {
    if (!editorMatchesResult) {
      toast.info("The editor has changed since this analysis, so the lines may no longer match.");
      return;
    }
    editorRef.current?.revealLines(startLine, endLine);
  };

  const lineCount = code.length === 0 ? 0 : code.split("\n").length;

  return (
    <PageContainer>
      <PageHeader
        title="Analyze code"
        description="Paste or upload source code, choose what to look for, and review the result below."
      />

      <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <section className="flex min-w-0 flex-col overflow-hidden rounded-xl border bg-card" aria-label="Source code">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b px-3 py-2">
            <div className="flex min-w-0 items-center gap-2 text-sm text-muted-foreground">
              <FileCode2 className="size-4 shrink-0" aria-hidden="true" />
              <span className="truncate font-mono text-xs">{fileName ?? "Untitled snippet"}</span>
            </div>
            <div className="flex items-center gap-1.5">
              <input
                ref={fileInputRef}
                type="file"
                className="sr-only"
                tabIndex={-1}
                aria-hidden="true"
                accept={ACCEPTED_EXTENSIONS.join(",")}
                onChange={(event) => {
                  void handleFile(event.target.files?.[0]);
                  event.target.value = "";
                }}
              />
              <Button variant="ghost" size="sm" disabled={busy} onClick={() => fileInputRef.current?.click()}>
                <Upload aria-hidden="true" />
                Upload file
              </Button>
              <Button
                variant="ghost"
                size="sm"
                disabled={busy}
                onClick={() => replaceCode(SAMPLES[language].code, SAMPLES[language].fileName)}
              >
                Load example
              </Button>
              <Button
                variant="ghost"
                size="sm"
                disabled={busy || (code.length === 0 && activeId === null)}
                onClick={handleReset}
              >
                <Eraser aria-hidden="true" />
                Clear
              </Button>
            </div>
          </div>

          <div
            className="h-[26rem] lg:h-[30rem]"
            onDragOver={(event) => event.preventDefault()}
            onDrop={(event) => {
              event.preventDefault();
              if (!busy) void handleFile(event.dataTransfer.files?.[0]);
            }}
          >
            <CodeEditor
              ref={editorRef}
              value={code}
              language={language}
              readOnly={busy}
              onChange={(next) => {
                setCode(next);
                if (inputError) setInputError(null);
              }}
              issues={editorMatchesResult ? current.issues : undefined}
              ariaLabel="Source code editor"
            />
          </div>

          <div className="flex items-center justify-between gap-3 border-t px-3 py-1.5 text-xs text-muted-foreground">
            <span>
              {code.length === 0
                ? "Paste code, drop a file, or load an example."
                : `${lineCount.toLocaleString()} ${lineCount === 1 ? "line" : "lines"}`}
            </span>
            <span className={cn("tabular-nums", overLimit && "font-medium text-destructive")}>
              {code.length.toLocaleString()} / {MAX_SOURCE_CHARS.toLocaleString()} characters
            </span>
          </div>
        </section>

        <aside className="rounded-xl border bg-card p-4" aria-label="Analysis configuration">
          <ConfigPanel
            language={language}
            mode={mode}
            depth={depth}
            onLanguageChange={setLanguage}
            onModeChange={setMode}
            onDepthChange={setDepth}
            onSubmit={handleSubmit}
            busy={busy}
            canSubmit={code.trim().length > 0 && !overLimit}
            health={health.data}
          />
        </aside>
      </div>

      {(inputError || submit.isError) && (
        <Alert variant="destructive">
          <AlertTitle>The analysis could not be started</AlertTitle>
          <AlertDescription>{inputError ?? errorMessage(submit.error)}</AlertDescription>
        </Alert>
      )}

      <div ref={resultsRef} className="scroll-mt-20">
        {activeId === null ? (
          <div className="rounded-lg border border-dashed">
            <EmptyState
              icon={ScanSearch}
              title="Results will appear here"
              description="Each analysis is saved to your history, so you can come back to it later."
            />
          </div>
        ) : analysis.isError ? (
          <div className="rounded-lg border">
            <ErrorState
              title="The result could not be loaded"
              error={analysis.error}
              onRetry={() => void analysis.refetch()}
            />
          </div>
        ) : !current || !finished ? (
          <ProgressPanel analysis={current ?? { stage: "QUEUED", mode }} />
        ) : current.status === "FAILED" ? (
          <Alert variant="destructive">
            <AlertTitle>The analysis failed</AlertTitle>
            <AlertDescription>
              {current.errorMessage ?? "The analysis could not be completed. Please try again."}
            </AlertDescription>
          </Alert>
        ) : (
          <section aria-label="Analysis results" className="grid gap-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-lg font-semibold tracking-tight">Results</h2>
              <Link
                href={`/analyses/${current.id}`}
                className={buttonVariants({ variant: "outline", size: "sm" })}
              >
                Open saved analysis
                <ExternalLink data-icon="inline-end" aria-hidden="true" />
              </Link>
            </div>
            <AnalysisResults analysis={current} onShowLines={showLines} />
          </section>
        )}
      </div>
    </PageContainer>
  );
}

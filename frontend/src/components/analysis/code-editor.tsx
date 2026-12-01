"use client";

import Editor, { DiffEditor, type BeforeMount, type OnMount } from "@monaco-editor/react";
import { Loader2 } from "lucide-react";
import { useEffect, useImperativeHandle, useRef, type Ref } from "react";

import type { Issue } from "@/lib/api/types";
import { LANGUAGE_META, type Language, type Severity } from "@/lib/constants";
import { cn } from "@/lib/utils";

type MonacoEditor = Parameters<OnMount>[0];
type DecorationsCollection = ReturnType<MonacoEditor["createDecorationsCollection"]>;

const THEME = "codelens-dark";

/** Matches the card surface so the editor reads as part of the page. */
const defineTheme: BeforeMount = (monaco) => {
  monaco.editor.defineTheme(THEME, {
    base: "vs-dark",
    inherit: true,
    rules: [],
    colors: {
      "editor.background": "#15181d",
      "editor.lineHighlightBackground": "#1c2027",
      "editorLineNumber.foreground": "#565d6b",
      "editorLineNumber.activeForeground": "#aab1bf",
      "editorGutter.background": "#15181d",
      "editorWidget.background": "#1b1f26",
      "diffEditor.insertedTextBackground": "#3fb98f26",
      "diffEditor.removedTextBackground": "#e5534b26",
      "diffEditor.insertedLineBackground": "#3fb98f14",
      "diffEditor.removedLineBackground": "#e5534b14",
      "scrollbarSlider.background": "#ffffff1a",
      "scrollbarSlider.hoverBackground": "#ffffff2b",
    },
  });
};

const baseOptions = {
  fontSize: 14.5,
  lineHeight: 23,
  fontFamily: "var(--font-geist-mono), ui-monospace, SFMono-Regular, Menlo, monospace",
  minimap: { enabled: false },
  scrollBeyondLastLine: false,
  automaticLayout: true,
  tabSize: 2,
  renderLineHighlight: "line",
  padding: { top: 12, bottom: 12 },
  scrollbar: { verticalScrollbarSize: 10, horizontalScrollbarSize: 10 },
  overviewRulerBorder: false,
  stickyScroll: { enabled: false },
} as const;

function EditorLoading() {
  return (
    <div className="flex h-full items-center justify-center text-muted-foreground" role="status">
      <Loader2 className="size-4 animate-spin" aria-hidden="true" />
      <span className="sr-only">Loading editor</span>
    </div>
  );
}

const SEVERITY_ORDER: Severity[] = ["INFO", "LOW", "MEDIUM", "HIGH", "CRITICAL"];

export interface CodeEditorHandle {
  revealLines: (startLine: number, endLine: number) => void;
}

interface CodeEditorProps {
  value: string;
  language: Language;
  onChange?: (value: string) => void;
  readOnly?: boolean;
  /** Issues whose lines are marked in the gutter and tinted by severity. */
  issues?: Pick<Issue, "severity" | "startLine" | "endLine" | "title">[];
  ariaLabel: string;
  className?: string;
  ref?: Ref<CodeEditorHandle>;
}

export function CodeEditor({
  value,
  language,
  onChange,
  readOnly = false,
  issues,
  ariaLabel,
  className,
  ref,
}: CodeEditorProps) {
  const editorRef = useRef<MonacoEditor | null>(null);
  const decorationsRef = useRef<DecorationsCollection | null>(null);
  const issuesRef = useRef(issues);

  const applyDecorations = (editor: MonacoEditor) => {
    const located = (issuesRef.current ?? [])
      .filter((issue) => issue.startLine != null)
      // Draw the most severe last so it wins where ranges overlap.
      .sort((a, b) => SEVERITY_ORDER.indexOf(a.severity) - SEVERITY_ORDER.indexOf(b.severity));
    const lineCount = editor.getModel()?.getLineCount() ?? 0;
    const decorations = located
      .filter((issue) => (issue.startLine as number) <= lineCount)
      .map((issue) => {
        const start = issue.startLine as number;
        const end = Math.min(issue.endLine ?? start, lineCount);
        const level = issue.severity.toLowerCase();
        return {
          range: { startLineNumber: start, startColumn: 1, endLineNumber: end, endColumn: 1 },
          options: {
            isWholeLine: true,
            className: `cl-line cl-line-${level}`,
            linesDecorationsClassName: `cl-gutter cl-gutter-${level}`,
            hoverMessage: { value: `**${issue.severity}** ${issue.title}` },
          },
        };
      });
    decorationsRef.current?.clear();
    decorationsRef.current = editor.createDecorationsCollection(decorations);
  };

  useEffect(() => {
    issuesRef.current = issues;
    if (editorRef.current) applyDecorations(editorRef.current);
  }, [issues, value]);

  useImperativeHandle(ref, () => ({
    revealLines: (startLine, endLine) => {
      const editor = editorRef.current;
      if (!editor) return;
      editor.revealLinesInCenterIfOutsideViewport(startLine, endLine);
      editor.setSelection({
        startLineNumber: startLine,
        startColumn: 1,
        endLineNumber: endLine,
        endColumn: editor.getModel()?.getLineMaxColumn(endLine) ?? 1,
      });
      editor.focus();
    },
  }));

  const handleMount: OnMount = (editor) => {
    editorRef.current = editor;
    applyDecorations(editor);
  };

  return (
    <div className={cn("h-full min-h-0 overflow-hidden", className)}>
      <Editor
        value={value}
        language={LANGUAGE_META[language].monaco}
        theme={THEME}
        beforeMount={defineTheme}
        onMount={handleMount}
        onChange={(next) => onChange?.(next ?? "")}
        loading={<EditorLoading />}
        options={{
          ...baseOptions,
          readOnly,
          domReadOnly: readOnly,
          ariaLabel,
          // Submitted code is displayed, never run: keep language services passive.
          quickSuggestions: !readOnly,
          contextmenu: !readOnly,
        }}
      />
    </div>
  );
}

interface CodeDiffProps {
  original: string;
  modified: string;
  language: Language;
  sideBySide: boolean;
  className?: string;
}

/** Read-only comparison of the submitted code and the suggested version. */
export function CodeDiff({ original, modified, language, sideBySide, className }: CodeDiffProps) {
  return (
    <div className={cn("h-full min-h-0 overflow-hidden", className)}>
      <DiffEditor
        original={original}
        modified={modified}
        language={LANGUAGE_META[language].monaco}
        theme={THEME}
        beforeMount={defineTheme}
        loading={<EditorLoading />}
        options={{
          ...baseOptions,
          readOnly: true,
          originalEditable: false,
          renderSideBySide: sideBySide,
          useInlineViewWhenSpaceIsLimited: false,
          renderOverviewRuler: false,
          renderMarginRevertIcon: false,
          ignoreTrimWhitespace: false,
          originalAriaLabel: "Original code",
          modifiedAriaLabel: "Suggested code",
        }}
      />
    </div>
  );
}

"use client";

import { FlaskConical, Loader2, Play } from "lucide-react";
import { useId } from "react";

import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import type { Health } from "@/lib/api/types";
import {
  ANALYSIS_DEPTHS,
  ANALYSIS_MODES,
  DEPTH_META,
  LANGUAGES,
  LANGUAGE_META,
  MODE_META,
  type AnalysisDepth,
  type AnalysisMode,
  type Language,
} from "@/lib/constants";
import { cn } from "@/lib/utils";

const languageItems = LANGUAGES.map((language) => ({
  value: language,
  label: LANGUAGE_META[language].label,
}));

interface ConfigPanelProps {
  language: Language;
  mode: AnalysisMode;
  depth: AnalysisDepth;
  onLanguageChange: (language: Language) => void;
  onModeChange: (mode: AnalysisMode) => void;
  onDepthChange: (depth: AnalysisDepth) => void;
  onSubmit: () => void;
  busy: boolean;
  canSubmit: boolean;
  health?: Health;
}

export function ConfigPanel({
  language,
  mode,
  depth,
  onLanguageChange,
  onModeChange,
  onDepthChange,
  onSubmit,
  busy,
  canSubmit,
  health,
}: ConfigPanelProps) {
  const id = useId();
  const analyzers = health?.staticAnalyzers ?? [];

  return (
    <form
      className="flex flex-col gap-5"
      onSubmit={(event) => {
        event.preventDefault();
        onSubmit();
      }}
    >
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-language`}>Language</Label>
        <Select
          items={languageItems}
          value={language}
          onValueChange={(value) => onLanguageChange(value as Language)}
          disabled={busy}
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

      <fieldset className="grid gap-1.5" disabled={busy}>
        <legend className="mb-1.5 text-sm font-medium">Analysis mode</legend>
        {ANALYSIS_MODES.map((option) => (
          <label
            key={option}
            className={cn(
              "flex cursor-pointer items-start gap-2.5 rounded-md border p-2.5 transition-colors has-focus-visible:ring-2 has-focus-visible:ring-ring",
              mode === option ? "border-primary/50 bg-primary/5" : "hover:bg-muted/50",
            )}
          >
            <input
              type="radio"
              name={`${id}-mode`}
              value={option}
              checked={mode === option}
              onChange={() => onModeChange(option)}
              className="mt-1 accent-(--primary)"
            />
            <span>
              <span className="block text-sm font-medium">{MODE_META[option].label}</span>
              <span className="block text-xs leading-relaxed text-muted-foreground">
                {MODE_META[option].description}
              </span>
            </span>
          </label>
        ))}
      </fieldset>

      <fieldset disabled={busy}>
        <legend className="mb-1.5 text-sm font-medium">Depth</legend>
        <div className="grid grid-cols-3 gap-1 rounded-md border p-1">
          {ANALYSIS_DEPTHS.map((option) => (
            <label
              key={option}
              className={cn(
                "cursor-pointer rounded px-2 py-1.5 text-center text-sm transition-colors has-focus-visible:ring-2 has-focus-visible:ring-ring",
                depth === option ? "bg-muted font-medium text-foreground" : "text-muted-foreground hover:text-foreground",
              )}
            >
              <input
                type="radio"
                name={`${id}-depth`}
                value={option}
                checked={depth === option}
                onChange={() => onDepthChange(option)}
                className="sr-only"
              />
              {DEPTH_META[option].label}
            </label>
          ))}
        </div>
        <p className="mt-1.5 text-xs text-muted-foreground">{DEPTH_META[depth].description}</p>
      </fieldset>

      <Button type="submit" size="lg" disabled={busy || !canSubmit} className="h-10">
        {busy ? <Loader2 className="animate-spin" aria-hidden="true" /> : <Play aria-hidden="true" />}
        {busy ? "Analyzing…" : "Analyze code"}
      </Button>

      {health && (
        <div className="grid gap-2 border-t pt-4 text-xs leading-relaxed text-muted-foreground">
          {health.llm.demo ? (
            <p className="flex items-start gap-2">
              <FlaskConical className="mt-0.5 size-3.5 shrink-0 text-warning" aria-hidden="true" />
              <span>
                Demo analyzer: no language model is configured on the server, so results come from
                built-in pattern rules.
              </span>
            </p>
          ) : (
            <p>
              Model: <span className="text-foreground">{health.llm.model}</span>
            </p>
          )}
          <p>
            Static analysis:{" "}
            <span className="text-foreground">
              {analyzers.length > 0 ? analyzers.join(", ") : "no analyzers available"}
            </span>
          </p>
        </div>
      )}
    </form>
  );
}

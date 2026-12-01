"use client";

import { Check, ChevronDown, CircleAlert, Minus, X } from "lucide-react";
import { Fragment, useState } from "react";

import { SeverityBadge } from "@/components/analysis/badges";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import type { CaseOutcome, CaseResult, FindingClassification } from "@/lib/api/evaluations";
import { LANGUAGE_META } from "@/lib/constants";
import { formatLineRange } from "@/lib/format";
import { cn } from "@/lib/utils";

const OUTCOME: Record<CaseOutcome, { label: string; className: string; icon: typeof Check }> = {
  DETECTED: { label: "Detected", className: "border-success/30 bg-success/10 text-success", icon: Check },
  MISSED: { label: "Missed", className: "border-destructive/30 bg-destructive/10 text-destructive", icon: X },
  ERROR: { label: "Analysis failed", className: "border-warning/30 bg-warning/10 text-warning", icon: CircleAlert },
};

const CLASSIFICATION: Record<FindingClassification, { label: string; className: string }> = {
  MATCH: { label: "Counted as the expected issue", className: "text-success" },
  DUPLICATE: { label: "Duplicate of the expected issue, ignored", className: "text-muted-foreground" },
  INFORMATIONAL: { label: "Info severity, ignored", className: "text-muted-foreground" },
  TOLERATED: { label: "Tolerated secondary finding, ignored", className: "text-muted-foreground" },
  FALSE_POSITIVE: { label: "False positive", className: "text-warning" },
};

function OutcomeBadge({ outcome }: { outcome: CaseOutcome }) {
  const { label, className, icon: Icon } = OUTCOME[outcome];
  return (
    <span className={cn("inline-flex h-5 items-center gap-1 rounded-full border px-2 text-[11px] font-medium whitespace-nowrap", className)}>
      <Icon className="size-3" aria-hidden="true" />
      {label}
    </span>
  );
}

function FixCell({ result }: { result: CaseResult }) {
  if (result.fixValidated == null) {
    return (
      <span className="inline-flex items-center gap-1 text-muted-foreground">
        <Minus className="size-3.5" aria-hidden="true" />
        Not checked
      </span>
    );
  }
  return result.fixValidated ? (
    <span className="inline-flex items-center gap-1 text-success">
      <Check className="size-3.5" aria-hidden="true" />
      Passed
    </span>
  ) : (
    <span className="inline-flex items-center gap-1 text-destructive">
      <X className="size-3.5" aria-hidden="true" />
      Failed
    </span>
  );
}

export function CaseResultsTable({ cases }: { cases: CaseResult[] }) {
  const [openId, setOpenId] = useState<string | null>(null);

  return (
    <Table>
      <TableHeader>
        <TableRow>
          <TableHead className="w-10">
            <span className="sr-only">Details</span>
          </TableHead>
          <TableHead>Test case</TableHead>
          <TableHead>Expected</TableHead>
          <TableHead>Result</TableHead>
          <TableHead>Matched finding</TableHead>
          <TableHead className="text-right">False positives</TableHead>
          <TableHead>Fix check</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {cases.map((result) => {
          const open = openId === result.datasetId;
          const panelId = `case-${result.datasetId}`;
          return (
            <Fragment key={result.datasetId}>
              <TableRow>
                <TableCell>
                  <button
                    type="button"
                    aria-expanded={open}
                    aria-controls={panelId}
                    aria-label={`${open ? "Hide" : "Show"} details for ${result.title}`}
                    onClick={() => setOpenId(open ? null : result.datasetId)}
                    className="flex size-7 items-center justify-center rounded-md text-muted-foreground outline-none hover:bg-muted hover:text-foreground focus-visible:ring-2 focus-visible:ring-ring"
                  >
                    <ChevronDown className={cn("size-4 transition-transform", open && "rotate-180")} aria-hidden="true" />
                  </button>
                </TableCell>
                <TableCell>
                  <div className="font-medium">{result.title}</div>
                  <div className="text-xs text-muted-foreground">{LANGUAGE_META[result.language].label}</div>
                </TableCell>
                <TableCell className="font-mono text-xs whitespace-nowrap text-muted-foreground">
                  {formatLineRange(result.expectedStartLine, result.expectedEndLine)}
                </TableCell>
                <TableCell>
                  <OutcomeBadge outcome={result.outcome} />
                </TableCell>
                <TableCell className="max-w-64">
                  {result.matchedTitle ? (
                    <>
                      <div className="truncate" title={result.matchedTitle}>
                        {result.matchedTitle}
                      </div>
                      <div className="font-mono text-xs text-muted-foreground">
                        {formatLineRange(result.matchedStartLine, result.matchedEndLine)}
                        {result.matchedSource && ` · ${result.matchedSource === "MERGED" ? "AI + static" : result.matchedSource === "STATIC" ? "static" : "AI"}`}
                      </div>
                    </>
                  ) : (
                    <span className="text-muted-foreground">—</span>
                  )}
                </TableCell>
                <TableCell className="text-right tabular-nums">{result.falsePositives}</TableCell>
                <TableCell className="whitespace-nowrap">
                  <FixCell result={result} />
                </TableCell>
              </TableRow>
              {open && (
                <TableRow id={panelId} className="hover:bg-transparent">
                  <TableCell />
                  <TableCell colSpan={6} className="whitespace-normal">
                    <div className="grid gap-4 py-2 text-sm">
                      <div>
                        <h3 className="text-xs font-medium tracking-wide text-muted-foreground uppercase">
                          Expected issue
                        </h3>
                        <p className="mt-1 leading-relaxed">{result.expectedIssue}</p>
                      </div>
                      {result.errorMessage && (
                        <p className="text-warning">{result.errorMessage}</p>
                      )}
                      {result.fixNote && (
                        <div>
                          <h3 className="text-xs font-medium tracking-wide text-muted-foreground uppercase">
                            Fix check
                          </h3>
                          <p className="mt-1">{result.fixNote}</p>
                        </div>
                      )}
                      <div>
                        <h3 className="text-xs font-medium tracking-wide text-muted-foreground uppercase">
                          Reported findings ({result.findings.length})
                        </h3>
                        {result.findings.length === 0 ? (
                          <p className="mt-1 text-muted-foreground">The analyzer reported nothing for this case.</p>
                        ) : (
                          <ul className="mt-2 grid gap-2">
                            {result.findings.map((finding, index) => (
                              <li key={`${finding.title}-${index}`} className="flex flex-wrap items-center gap-x-2.5 gap-y-1">
                                <SeverityBadge severity={finding.severity} />
                                <span>{finding.title}</span>
                                <span className="font-mono text-xs text-muted-foreground">
                                  {formatLineRange(finding.startLine, finding.endLine)}
                                </span>
                                <span className={cn("text-xs", CLASSIFICATION[finding.classification].className)}>
                                  {CLASSIFICATION[finding.classification].label}
                                </span>
                              </li>
                            ))}
                          </ul>
                        )}
                      </div>
                      <p className="text-xs text-muted-foreground tabular-nums">
                        Analysis time: {(result.durationMs / 1000).toFixed(1)} s
                      </p>
                    </div>
                  </TableCell>
                </TableRow>
              )}
            </Fragment>
          );
        })}
      </TableBody>
    </Table>
  );
}

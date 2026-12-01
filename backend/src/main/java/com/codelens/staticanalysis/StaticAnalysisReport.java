package com.codelens.staticanalysis;

import java.util.List;

/**
 * @param findings    everything the analyzers reported
 * @param toolsRun    analyzers that ran successfully (even with no findings)
 * @param toolsFailed analyzers that were applicable but failed or timed out
 */
public record StaticAnalysisReport(List<StaticFinding> findings, List<String> toolsRun, List<String> toolsFailed) {

    public static StaticAnalysisReport empty() {
        return new StaticAnalysisReport(List.of(), List.of(), List.of());
    }
}

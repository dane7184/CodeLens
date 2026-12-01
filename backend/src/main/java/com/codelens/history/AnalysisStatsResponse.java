package com.codelens.history;

import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Dashboard figures, all computed from the signed-in user's own analyses. */
public record AnalysisStatsResponse(
        long totalAnalyses,
        long totalIssues,
        long criticalIssues,
        long highIssues,
        Map<Severity, Long> severityCounts,
        List<LanguageCount> languages,
        List<DailyCount> activity) {

    public record LanguageCount(Language language, long count) {
    }

    public record DailyCount(LocalDate date, long count) {
    }
}

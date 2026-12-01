package com.codelens.analysis.dto;

import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.AnalysisStatus;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** A row in the history list. It leaves out the source code and findings. */
public record AnalysisSummaryResponse(
        UUID id,
        String title,
        Language language,
        AnalysisMode mode,
        AnalysisStatus status,
        String summary,
        int issueCount,
        Map<Severity, Long> severityCounts,
        Instant createdAt) {
}

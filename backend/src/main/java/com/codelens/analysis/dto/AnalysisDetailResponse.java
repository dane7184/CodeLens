package com.codelens.analysis.dto;

import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.AnalysisStage;
import com.codelens.analysis.model.AnalysisStatus;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.pipeline.Explanation;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * @param demoProvider true when the result came from the built-in pattern
 *                     rules instead of a language model
 */
public record AnalysisDetailResponse(
        UUID id,
        String title,
        Language language,
        AnalysisMode mode,
        AnalysisDepth depth,
        AnalysisStatus status,
        AnalysisStage stage,
        String sourceCode,
        String summary,
        Explanation explanation,
        List<IssueResponse> issues,
        Map<Severity, Long> severityCounts,
        String correctedCode,
        String llmProvider,
        String llmModel,
        boolean demoProvider,
        List<String> staticTools,
        String errorMessage,
        Instant createdAt,
        Instant completedAt) {
}

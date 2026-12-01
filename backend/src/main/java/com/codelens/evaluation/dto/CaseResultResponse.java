package com.codelens.evaluation.dto;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.evaluation.EvaluationCaseResult;
import java.util.List;

public record CaseResultResponse(
        String datasetId,
        String title,
        Language language,
        IssueCategory category,
        Severity severity,
        int expectedStartLine,
        int expectedEndLine,
        String expectedIssue,
        EvaluationCaseResult.Outcome outcome,
        int reportedIssues,
        int falsePositives,
        String matchedTitle,
        Integer matchedStartLine,
        Integer matchedEndLine,
        String matchedSource,
        Boolean fixValidated,
        String fixNote,
        List<ReportedFinding> findings,
        String errorMessage,
        long durationMs) {

    /** One finding the analyzer reported for the case, and how the matcher classified it. */
    public record ReportedFinding(
            String title,
            String category,
            String severity,
            Integer startLine,
            Integer endLine,
            String sourceType,
            String classification) {
    }
}

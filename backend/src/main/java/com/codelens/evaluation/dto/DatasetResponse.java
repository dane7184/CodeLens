package com.codelens.evaluation.dto;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.evaluation.EvaluationDataset;

public record DatasetResponse(
        String id,
        String title,
        Language language,
        IssueCategory category,
        Severity severity,
        String sourceCode,
        String expectedIssue,
        int expectedStartLine,
        int expectedEndLine,
        String correctedReferenceCode,
        boolean expectedDetected) {

    public static DatasetResponse from(EvaluationDataset dataset) {
        return new DatasetResponse(
                dataset.getId(),
                dataset.getTitle(),
                dataset.getLanguage(),
                dataset.getCategory(),
                dataset.getSeverity(),
                dataset.getSourceCode(),
                dataset.getExpectedIssue(),
                dataset.getExpectedStartLine(),
                dataset.getExpectedEndLine(),
                dataset.getCorrectedReferenceCode(),
                dataset.isExpectedDetected());
    }
}

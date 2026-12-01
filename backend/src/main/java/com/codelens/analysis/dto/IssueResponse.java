package com.codelens.analysis.dto;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;
import com.codelens.analysis.persistence.AnalysisIssue;
import java.util.UUID;

public record IssueResponse(
        UUID id,
        String title,
        IssueCategory category,
        Severity severity,
        Double confidence,
        Integer startLine,
        Integer endLine,
        String description,
        String rootCause,
        String impact,
        String suggestedFix,
        String correctedCode,
        SourceType sourceType,
        String tool,
        String ruleId) {

    public static IssueResponse from(AnalysisIssue issue) {
        return new IssueResponse(
                issue.getId(),
                issue.getTitle(),
                issue.getCategory(),
                issue.getSeverity(),
                issue.getConfidence(),
                issue.getStartLine(),
                issue.getEndLine(),
                issue.getDescription(),
                issue.getRootCause(),
                issue.getImpact(),
                issue.getSuggestedFix(),
                issue.getCorrectedCode(),
                issue.getSourceType(),
                issue.getTool(),
                issue.getRuleId());
    }
}

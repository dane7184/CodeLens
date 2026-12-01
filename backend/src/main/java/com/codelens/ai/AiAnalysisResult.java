package com.codelens.ai;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import java.util.List;

/** A validated model reply. Every field has been checked and normalized by {@link AiResponseParser}. */
public record AiAnalysisResult(
        String summary,
        String purpose,
        List<FlowStep> executionFlow,
        List<Component> components,
        List<Issue> issues,
        List<String> overallRecommendations,
        String correctedSource) {

    public record FlowStep(int step, String description) {
    }

    public record Component(String name, String description) {
    }

    /**
     * @param startLine null when the model did not give a valid location; the
     *                  parser never substitutes a guess
     */
    public record Issue(
            String title,
            IssueCategory category,
            Severity severity,
            double confidence,
            Integer startLine,
            Integer endLine,
            String description,
            String rootCause,
            String impact,
            String suggestedFix,
            String correctedCode) {
    }
}

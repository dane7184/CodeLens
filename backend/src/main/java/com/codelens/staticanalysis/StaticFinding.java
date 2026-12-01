package com.codelens.staticanalysis;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;

/**
 * One result from a static analyzer, already mapped to CodeLens severities
 * and categories.
 *
 * @param startLine 1-based, or null when the tool did not report a location
 */
public record StaticFinding(
        String tool,
        String ruleId,
        String message,
        Severity severity,
        IssueCategory category,
        Integer startLine,
        Integer endLine) {
}

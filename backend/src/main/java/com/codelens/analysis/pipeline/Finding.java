package com.codelens.analysis.pipeline;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;

/**
 * A normalized finding, whatever produced it.
 *
 * @param confidence model confidence from 0 to 1, or null for rule-based findings
 * @param startLine  first affected line (1-based), or null when not established
 * @param tool       static analyzer that reported it, or null for AI-only findings
 */
public record Finding(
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

    public boolean hasLocation() {
        return startLine != null && endLine != null;
    }

    /** True when both findings have a location and their ranges come within {@code tolerance} lines. */
    public boolean overlaps(Finding other, int tolerance) {
        return hasLocation() && other.hasLocation()
                && startLine <= other.endLine + tolerance
                && other.startLine <= endLine + tolerance;
    }
}

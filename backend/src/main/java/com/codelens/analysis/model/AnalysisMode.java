package com.codelens.analysis.model;

public enum AnalysisMode {
    EXPLAIN,
    BUGS,
    SECURITY,
    FULL;

    /** Explain-only analyses do not look for issues at all. */
    public boolean detectsIssues() {
        return this != EXPLAIN;
    }

    /** Whether a finding of the given category belongs in a result for this mode. */
    public boolean includes(IssueCategory category) {
        return switch (this) {
            case EXPLAIN -> false;
            case SECURITY -> category == IssueCategory.SECURITY;
            case BUGS, FULL -> true;
        };
    }
}

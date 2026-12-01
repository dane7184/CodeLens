package com.codelens.analysis.model;

/** Progress of a running analysis, reported to the client while it polls. */
public enum AnalysisStage {
    QUEUED,
    VALIDATING,
    STATIC_ANALYSIS,
    AI_ANALYSIS,
    MERGING,
    DONE
}

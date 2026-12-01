package com.codelens.analysis.model;

/** Where a finding came from. MERGED means a tool and the model reported the same issue. */
public enum SourceType {
    AI,
    STATIC,
    MERGED
}

package com.codelens.analysis.model;

/** Declared from most to least severe; {@link #ordinal()} is the sort rank. */
public enum Severity {
    CRITICAL,
    HIGH,
    MEDIUM,
    LOW,
    INFO;

    public boolean isAtLeast(Severity other) {
        return ordinal() <= other.ordinal();
    }

    public static Severity mostSevere(Severity a, Severity b) {
        return a.ordinal() <= b.ordinal() ? a : b;
    }
}

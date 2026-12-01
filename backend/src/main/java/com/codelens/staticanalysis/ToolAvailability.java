package com.codelens.staticanalysis;

import java.util.function.BooleanSupplier;

/**
 * Caches whether an external tool is installed. A missing tool is re-checked
 * every few minutes so installing it does not require a restart.
 */
final class ToolAvailability {

    private static final long RECHECK_MILLIS = 5 * 60 * 1000L;

    private final BooleanSupplier probe;
    private volatile Boolean available;
    private volatile long checkedAt;

    ToolAvailability(BooleanSupplier probe) {
        this.probe = probe;
    }

    boolean check() {
        Boolean current = available;
        long now = System.currentTimeMillis();
        if (current != null && (current || now - checkedAt < RECHECK_MILLIS)) {
            return current;
        }
        synchronized (this) {
            if (available == null || (!available && System.currentTimeMillis() - checkedAt >= RECHECK_MILLIS)) {
                available = probe.getAsBoolean();
                checkedAt = System.currentTimeMillis();
            }
            return available;
        }
    }
}

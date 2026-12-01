package com.codelens.evaluation;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Checks a suggested fix without running it. The fix passes when the corrected
 * code contains the constructs a real fix needs and no longer contains the
 * defective construct, as described by the case's {@link FixChecks}.
 *
 * <p>This is a structural check, not proof of correctness: it catches fixes
 * that are missing or that leave the defect in place.
 */
public final class FixValidator {

    private FixValidator() {
    }

    public record Result(boolean validated, String note) {
    }

    /**
     * @param candidates corrected code offered by the analyzer for this issue
     *                   (the finding's snippet and the full corrected file);
     *                   nulls are ignored, and one passing candidate is enough
     */
    public static Result validate(FixChecks checks, List<String> candidates) {
        List<String> usable = candidates.stream().filter(Objects::nonNull).filter(code -> !code.isBlank()).toList();
        if (usable.isEmpty()) {
            return new Result(false, "No corrected code was suggested.");
        }
        String lastReason = "";
        for (String code : usable) {
            String reason = failureReason(checks, code);
            if (reason == null) {
                return new Result(true, "The suggested code passes the fix checks.");
            }
            lastReason = reason;
        }
        return new Result(false, lastReason);
    }

    private static String failureReason(FixChecks checks, String code) {
        for (String pattern : checks.mustNotMatch()) {
            if (Pattern.compile(pattern).matcher(code).find()) {
                return "The suggested code still contains the defective construct.";
            }
        }
        for (String pattern : checks.mustMatch()) {
            if (!Pattern.compile(pattern).matcher(code).find()) {
                return "The suggested code is missing an expected part of the fix.";
            }
        }
        return null;
    }
}

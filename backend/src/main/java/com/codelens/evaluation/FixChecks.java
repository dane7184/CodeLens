package com.codelens.evaluation;

import java.util.List;

/**
 * Regular expressions a suggested fix is checked against.
 *
 * @param mustMatch    every pattern must be found in the suggested code
 * @param mustNotMatch no pattern may be found (the defective construct is gone)
 */
public record FixChecks(List<String> mustMatch, List<String> mustNotMatch) {

    public FixChecks {
        mustMatch = mustMatch == null ? List.of() : mustMatch;
        mustNotMatch = mustNotMatch == null ? List.of() : mustNotMatch;
    }
}

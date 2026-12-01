package com.codelens.evaluation;

import java.util.List;

/**
 * @param required  keyword groups identifying the expected defect; a finding
 *                  must contain a term from every group
 * @param tolerated signatures (each a list of groups) of legitimate secondary
 *                  findings that are neither rewarded nor counted as false positives
 */
public record MatchRules(List<List<String>> required, List<List<List<String>>> tolerated) {

    public MatchRules {
        required = required == null ? List.of() : required;
        tolerated = tolerated == null ? List.of() : tolerated;
    }
}

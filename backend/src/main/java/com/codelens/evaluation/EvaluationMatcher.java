package com.codelens.evaluation;

import com.codelens.analysis.model.Severity;
import com.codelens.analysis.pipeline.Finding;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Decides, for one test case, which reported findings count as the expected
 * issue, which are tolerated, and which are false positives.
 *
 * <h2>Matching rules</h2>
 *
 * A finding <b>matches the expected issue</b> only when both hold:
 * <ol>
 *   <li><b>Location.</b> It has a line range, and that range overlaps the
 *       expected range widened by {@value #LINE_TOLERANCE} line on each side.
 *       A finding with no location never matches.</li>
 *   <li><b>Substance.</b> Its title, description and root cause, taken
 *       together and lower-cased, contain at least one term from <em>every</em>
 *       required keyword group of the case. The groups describe the defect
 *       itself, for example {@code [sql|query] AND [inject|concatenat|...]}.</li>
 * </ol>
 * Category and severity are deliberately <b>not</b> part of matching: a
 * finding is not correct merely because it carries the right label.
 *
 * <p>Every other finding is classified as:
 * <ul>
 *   <li><b>duplicate</b>: a second finding that also matches the expected
 *       issue. Ignored (the issue is counted once).</li>
 *   <li><b>informational</b>: severity INFO. Ignored, since INFO findings are
 *       observations rather than defect claims.</li>
 *   <li><b>tolerated</b>: matches one of the case's tolerated signatures,
 *       which list real secondary observations about the snippet (for
 *       example, a missing HTTP status check). Ignored.</li>
 *   <li><b>false positive</b>: anything else.</li>
 * </ul>
 */
public final class EvaluationMatcher {

    public static final int LINE_TOLERANCE = 1;

    private EvaluationMatcher() {
    }

    public enum Classification {
        MATCH,
        DUPLICATE,
        INFORMATIONAL,
        TOLERATED,
        FALSE_POSITIVE
    }

    public record ClassifiedFinding(Finding finding, Classification classification) {
    }

    /**
     * @param matched the finding counted as the true positive, or null when the issue was missed
     */
    public record CaseEvaluation(Finding matched, List<ClassifiedFinding> findings) {

        public boolean detected() {
            return matched != null;
        }

        public int falsePositives() {
            return (int) findings.stream()
                    .filter(item -> item.classification() == Classification.FALSE_POSITIVE)
                    .count();
        }
    }

    public static CaseEvaluation evaluate(EvaluationDataset dataset, MatchRules rules, List<Finding> findings) {
        Finding matched = null;
        List<ClassifiedFinding> classified = new ArrayList<>();
        for (Finding finding : findings) {
            Classification classification;
            if (matchesExpected(dataset, rules, finding)) {
                classification = matched == null ? Classification.MATCH : Classification.DUPLICATE;
                if (matched == null) {
                    matched = finding;
                }
            } else if (finding.severity() == Severity.INFO) {
                classification = Classification.INFORMATIONAL;
            } else if (isTolerated(rules, finding)) {
                classification = Classification.TOLERATED;
            } else {
                classification = Classification.FALSE_POSITIVE;
            }
            classified.add(new ClassifiedFinding(finding, classification));
        }
        return new CaseEvaluation(matched, List.copyOf(classified));
    }

    static boolean matchesExpected(EvaluationDataset dataset, MatchRules rules, Finding finding) {
        return overlapsExpectedLines(dataset, finding) && containsAllGroups(text(finding), rules.required());
    }

    static boolean overlapsExpectedLines(EvaluationDataset dataset, Finding finding) {
        if (!finding.hasLocation()) {
            return false;
        }
        return finding.startLine() <= dataset.getExpectedEndLine() + LINE_TOLERANCE
                && finding.endLine() >= dataset.getExpectedStartLine() - LINE_TOLERANCE;
    }

    private static boolean isTolerated(MatchRules rules, Finding finding) {
        String text = text(finding);
        return rules.tolerated().stream().anyMatch(signature -> containsAllGroups(text, signature));
    }

    /** True when the text contains at least one term from each group. An empty rule never matches. */
    private static boolean containsAllGroups(String text, List<List<String>> groups) {
        if (groups == null || groups.isEmpty()) {
            return false;
        }
        return groups.stream().allMatch(group ->
                group.stream().anyMatch(term -> text.contains(term.toLowerCase(Locale.ROOT))));
    }

    private static String text(Finding finding) {
        return String.join(" ",
                        finding.title(),
                        finding.description() == null ? "" : finding.description(),
                        finding.rootCause() == null ? "" : finding.rootCause())
                .toLowerCase(Locale.ROOT);
    }
}

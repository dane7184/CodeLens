package com.codelens.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;
import com.codelens.analysis.pipeline.Finding;
import com.codelens.evaluation.EvaluationMatcher.CaseEvaluation;
import com.codelens.evaluation.EvaluationMatcher.Classification;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class EvaluationRulesTest {

    @Nested
    class Metrics {

        @Test
        void computesDetectionRatePrecisionAndF1() {
            EvaluationMetrics metrics = EvaluationMetrics.of(8, 4, 2);

            assertThat(metrics.detectionRate()).isCloseTo(0.8, within(1e-9));      // 8 / (8 + 2)
            assertThat(metrics.precision()).isCloseTo(8.0 / 12, within(1e-9));     // 8 / (8 + 4)
            // 2PR / (P + R) = 2 * 0.6667 * 0.8 / 1.4667
            assertThat(metrics.f1Score()).isCloseTo(0.727272727, within(1e-6));
        }

        @Test
        void perfectRunScoresOneEverywhere() {
            EvaluationMetrics metrics = EvaluationMetrics.of(10, 0, 0);

            assertThat(metrics.detectionRate()).isEqualTo(1.0);
            assertThat(metrics.precision()).isEqualTo(1.0);
            assertThat(metrics.f1Score()).isEqualTo(1.0);
        }

        @Test
        void nothingDetectedGivesZeroRecallAndUndefinedPrecision() {
            EvaluationMetrics metrics = EvaluationMetrics.of(0, 0, 10);

            assertThat(metrics.detectionRate()).isEqualTo(0.0);
            // No findings were reported at all, so precision has no denominator.
            assertThat(metrics.precision()).isNull();
            assertThat(metrics.f1Score()).isNull();
        }

        @Test
        void onlyFalsePositivesGivesZeroF1() {
            EvaluationMetrics metrics = EvaluationMetrics.of(0, 5, 5);

            assertThat(metrics.detectionRate()).isEqualTo(0.0);
            assertThat(metrics.precision()).isEqualTo(0.0);
            assertThat(metrics.f1Score()).isEqualTo(0.0);
        }

        @Test
        void emptyRunIsUndefinedRatherThanPerfect() {
            EvaluationMetrics metrics = EvaluationMetrics.of(0, 0, 0);

            assertThat(metrics.detectionRate()).isNull();
            assertThat(metrics.precision()).isNull();
            assertThat(metrics.f1Score()).isNull();
        }

        @Test
        void fixValidationRateIsOverDetectedIssues() {
            assertThat(EvaluationMetrics.fixValidationRate(3, 4)).isEqualTo(0.75);
            assertThat(EvaluationMetrics.fixValidationRate(0, 0)).isNull();
        }

        @Test
        void rejectsNegativeCounts() {
            assertThatThrownBy(() -> EvaluationMetrics.of(-1, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class Matching {

        private final EvaluationDataset dataset = dataset(15, 17);
        private final MatchRules rules = new MatchRules(
                List.of(List.of("sql", "query"), List.of("inject", "concatenat", "parameteriz")),
                List.of(List.of(List.of("resource", "leak"))));

        @Test
        void matchesWhenLinesOverlapAndEveryKeywordGroupIsPresent() {
            Finding finding = finding("Potential SQL injection", "User input is concatenated.", 15, 15,
                    IssueCategory.SECURITY, Severity.CRITICAL);

            CaseEvaluation evaluation = EvaluationMatcher.evaluate(dataset, rules, List.of(finding));

            assertThat(evaluation.detected()).isTrue();
            assertThat(evaluation.matched()).isSameAs(finding);
            assertThat(evaluation.falsePositives()).isZero();
        }

        @Test
        void doesNotMatchOnCategoryAndSeverityAlone() {
            // Right label, right place, but it describes a different problem.
            Finding finding = finding("Weak password policy", "Passwords are not checked for length.", 15, 16,
                    IssueCategory.SECURITY, Severity.CRITICAL);

            CaseEvaluation evaluation = EvaluationMatcher.evaluate(dataset, rules, List.of(finding));

            assertThat(evaluation.detected()).isFalse();
            assertThat(evaluation.falsePositives()).isEqualTo(1);
        }

        @Test
        void doesNotMatchTheRightDescriptionInTheWrongPlace() {
            Finding finding = finding("SQL injection", "The query is concatenated.", 3, 4,
                    IssueCategory.SECURITY, Severity.CRITICAL);

            assertThat(EvaluationMatcher.evaluate(dataset, rules, List.of(finding)).detected()).isFalse();
        }

        @Test
        void requiresATermFromEveryGroupNotJustOne() {
            Finding finding = finding("Slow SQL query", "The query scans the whole table.", 15, 15,
                    IssueCategory.PERFORMANCE, Severity.LOW);

            assertThat(EvaluationMatcher.evaluate(dataset, rules, List.of(finding)).detected()).isFalse();
        }

        @Test
        void allowsOneLineOfToleranceAroundTheExpectedRange() {
            assertThat(detects(14, 14)).isTrue();   // one line above
            assertThat(detects(18, 18)).isTrue();   // one line below
            assertThat(detects(13, 13)).isFalse();
            assertThat(detects(19, 22)).isFalse();
            assertThat(detects(1, 30)).isTrue();    // a wide range that contains it
        }

        @Test
        void aFindingWithoutALocationNeverMatches() {
            Finding finding = finding("SQL injection", "The query is concatenated.", null, null,
                    IssueCategory.SECURITY, Severity.CRITICAL);

            CaseEvaluation evaluation = EvaluationMatcher.evaluate(dataset, rules, List.of(finding));

            assertThat(evaluation.detected()).isFalse();
            assertThat(evaluation.falsePositives()).isEqualTo(1);
        }

        @Test
        void matchingIsCaseInsensitiveAndReadsTheRootCause() {
            Finding finding = new Finding("Unsafe statement", IssueCategory.BUG, Severity.LOW, 0.4, 16, 16,
                    "Built from user input.", "The SQL text is CONCATENATED with the username.", null, null, null,
                    SourceType.AI, null, null);

            assertThat(EvaluationMatcher.evaluate(dataset, rules, List.of(finding)).detected()).isTrue();
        }

        @Test
        void classifiesDuplicatesInformationalToleratedAndFalsePositives() {
            Finding match = finding("SQL injection", "The query is concatenated.", 15, 15,
                    IssueCategory.SECURITY, Severity.CRITICAL);
            Finding duplicate = finding("Query built by concatenation", "SQL is concatenated.", 16, 16,
                    IssueCategory.SECURITY, Severity.HIGH);
            Finding info = finding("Naming", "The method name is vague.", 14, 14,
                    IssueCategory.CODE_QUALITY, Severity.INFO);
            Finding tolerated = finding("Possible resource leak", "The statement may leak.", 16, 16,
                    IssueCategory.RESOURCE_MANAGEMENT, Severity.MEDIUM);
            Finding wrong = finding("Unused import", "An import is never used.", 2, 2,
                    IssueCategory.CODE_QUALITY, Severity.LOW);

            CaseEvaluation evaluation = EvaluationMatcher.evaluate(
                    dataset, rules, List.of(match, duplicate, info, tolerated, wrong));

            assertThat(evaluation.matched()).isSameAs(match);
            assertThat(evaluation.findings()).extracting(EvaluationMatcher.ClassifiedFinding::classification)
                    .containsExactly(
                            Classification.MATCH, Classification.DUPLICATE, Classification.INFORMATIONAL,
                            Classification.TOLERATED, Classification.FALSE_POSITIVE);
            assertThat(evaluation.falsePositives()).isEqualTo(1);
        }

        @Test
        void noFindingsMeansMissedWithNoFalsePositives() {
            CaseEvaluation evaluation = EvaluationMatcher.evaluate(dataset, rules, List.of());

            assertThat(evaluation.detected()).isFalse();
            assertThat(evaluation.falsePositives()).isZero();
        }

        @Test
        void emptyRequiredRulesNeverMatchAnything() {
            Finding finding = finding("Anything", "At the right place.", 15, 15, IssueCategory.BUG, Severity.HIGH);

            assertThat(EvaluationMatcher.evaluate(dataset, new MatchRules(List.of(), List.of()), List.of(finding))
                    .detected()).isFalse();
        }

        private boolean detects(int start, int end) {
            Finding finding = finding("SQL injection", "The query is concatenated.", start, end,
                    IssueCategory.SECURITY, Severity.CRITICAL);
            return EvaluationMatcher.evaluate(dataset, rules, List.of(finding)).detected();
        }
    }

    @Nested
    class FixValidation {

        private final FixChecks checks = new FixChecks(
                List.of("prepareStatement|PreparedStatement", "\\?"), List.of("\\+\\s*username"));

        @Test
        void passesWhenTheFixIsPresentAndTheDefectIsGone() {
            String fixed = "PreparedStatement st = c.prepareStatement(\"SELECT 1 FROM a WHERE u = ?\");";

            assertThat(FixValidator.validate(checks, List.of(fixed)).validated()).isTrue();
        }

        @Test
        void failsWhenTheDefectiveConstructRemains() {
            String stillBroken = "PreparedStatement st = c.prepareStatement(\"SELECT ? FROM a WHERE u = '\" + username);";

            FixValidator.Result result = FixValidator.validate(checks, List.of(stillBroken));

            assertThat(result.validated()).isFalse();
            assertThat(result.note()).contains("still contains");
        }

        @Test
        void failsWhenPartOfTheFixIsMissing() {
            FixValidator.Result result = FixValidator.validate(checks, List.of("String q = \"SELECT 1\";"));

            assertThat(result.validated()).isFalse();
            assertThat(result.note()).contains("missing");
        }

        @Test
        void failsWhenNoCodeWasSuggested() {
            FixValidator.Result result = FixValidator.validate(checks, Arrays.asList(null, "  "));

            assertThat(result.validated()).isFalse();
            assertThat(result.note()).contains("No corrected code");
        }

        @Test
        void oneGoodCandidateIsEnough() {
            String snippet = "String q = \"SELECT 1\";";
            String fullFile = "PreparedStatement st = c.prepareStatement(\"SELECT 1 FROM a WHERE u = ?\");";

            assertThat(FixValidator.validate(checks, Arrays.asList(snippet, null, fullFile)).validated()).isTrue();
        }
    }

    private static EvaluationDataset dataset(int start, int end) {
        EvaluationDataset dataset = new EvaluationDataset();
        dataset.setId("case");
        dataset.setExpectedStartLine(start);
        dataset.setExpectedEndLine(end);
        return dataset;
    }

    private static Finding finding(
            String title, String description, Integer start, Integer end, IssueCategory category, Severity severity) {
        return new Finding(title, category, severity, 0.9, start, end, description, null, null, null, null,
                SourceType.AI, null, null);
    }
}

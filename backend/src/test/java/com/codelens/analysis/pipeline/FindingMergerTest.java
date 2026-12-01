package com.codelens.analysis.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import com.codelens.ai.AiAnalysisResult.Issue;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;
import com.codelens.staticanalysis.StaticFinding;
import java.util.List;
import org.junit.jupiter.api.Test;

class FindingMergerTest {

    private final FindingMerger merger = new FindingMerger();

    @Test
    void mergesAStaticFindingIntoTheAiIssueOnTheSameLinesAndCategory() {
        Issue ai = issue("Potential SQL injection", IssueCategory.SECURITY, Severity.HIGH, 4, 5);
        StaticFinding tool = finding("semgrep", "codelens.java.sql-string-concatenation",
                "SQL statement built by concatenating a value.", Severity.CRITICAL, IssueCategory.SECURITY, 4, 4);

        List<Finding> merged = merger.merge(List.of(ai), List.of(tool), AnalysisMode.FULL);

        assertThat(merged).singleElement().satisfies(finding -> {
            assertThat(finding.sourceType()).isEqualTo(SourceType.MERGED);
            assertThat(finding.title()).isEqualTo("Potential SQL injection");
            assertThat(finding.description()).isEqualTo("AI description");
            assertThat(finding.tool()).isEqualTo("semgrep");
            assertThat(finding.ruleId()).isEqualTo("codelens.java.sql-string-concatenation");
            // The more severe of the two assessments wins.
            assertThat(finding.severity()).isEqualTo(Severity.CRITICAL);
            assertThat(finding.confidence()).isEqualTo(0.8);
        });
    }

    @Test
    void mergesAcrossCategoriesWhenTheDescriptionsShareVocabulary() {
        Issue ai = issue("Hardcoded API secret exposed", IssueCategory.BUG, Severity.HIGH, 1, 1);
        StaticFinding tool = finding("semgrep", "codelens.js.hardcoded-secret",
                "A secret appears to be hardcoded in source.", Severity.HIGH, IssueCategory.SECURITY, 1, 1);

        assertThat(merger.merge(List.of(ai), List.of(tool), AnalysisMode.FULL))
                .singleElement()
                .satisfies(finding -> assertThat(finding.sourceType()).isEqualTo(SourceType.MERGED));
    }

    @Test
    void keepsFindingsSeparateWhenTheyAreInDifferentPlaces() {
        Issue ai = issue("Potential SQL injection", IssueCategory.SECURITY, Severity.HIGH, 4, 5);
        StaticFinding tool = finding("semgrep", "rule", "Hardcoded credential.", Severity.HIGH,
                IssueCategory.SECURITY, 20, 20);

        assertThat(merger.merge(List.of(ai), List.of(tool), AnalysisMode.FULL))
                .extracting(Finding::sourceType)
                .containsExactlyInAnyOrder(SourceType.AI, SourceType.STATIC);
    }

    @Test
    void keepsFindingsSeparateWhenTheyOverlapButDescribeDifferentThings() {
        Issue ai = issue("Loop never terminates", IssueCategory.LOGIC, Severity.HIGH, 4, 6);
        StaticFinding tool = finding("eslint", "no-unused-vars", "'tmp' is assigned but never read.", Severity.INFO,
                IssueCategory.CODE_QUALITY, 5, 5);

        assertThat(merger.merge(List.of(ai), List.of(tool), AnalysisMode.FULL)).hasSize(2);
    }

    @Test
    void neverMergesFindingsWithoutALocation() {
        Issue ai = issue("Potential SQL injection", IssueCategory.SECURITY, Severity.HIGH, null, null);
        StaticFinding tool = finding("semgrep", "rule", "SQL injection.", Severity.HIGH, IssueCategory.SECURITY, 4, 4);

        assertThat(merger.merge(List.of(ai), List.of(tool), AnalysisMode.FULL)).hasSize(2);
    }

    @Test
    void staticOnlyFindingsKeepTheirSourceAndHaveNoConfidence() {
        StaticFinding tool = finding("eslint", "no-eval", "eval can be harmful.", Severity.HIGH,
                IssueCategory.SECURITY, 3, 3);

        assertThat(merger.merge(List.of(), List.of(tool), AnalysisMode.FULL)).singleElement().satisfies(finding -> {
            assertThat(finding.sourceType()).isEqualTo(SourceType.STATIC);
            assertThat(finding.confidence()).isNull();
            assertThat(finding.title()).isEqualTo("No eval");
            assertThat(finding.description()).isEqualTo("eval can be harmful.");
            assertThat(finding.tool()).isEqualTo("eslint");
        });
    }

    @Test
    void removesExactRepeatsFromTheSameSource() {
        StaticFinding first = finding("eslint", "no-eval", "eval can be harmful.", Severity.HIGH,
                IssueCategory.SECURITY, 3, 3);
        Issue repeated = issue("Division by zero", IssueCategory.BUG, Severity.HIGH, 9, 9);

        List<Finding> merged = merger.merge(List.of(repeated, repeated), List.of(first, first), AnalysisMode.FULL);

        assertThat(merged).hasSize(2);
    }

    @Test
    void securityModeKeepsOnlySecurityFindings() {
        Issue bug = issue("Off by one", IssueCategory.BUG, Severity.HIGH, 2, 2);
        Issue security = issue("Injection", IssueCategory.SECURITY, Severity.HIGH, 8, 8);
        StaticFinding quality = finding("eslint", "eqeqeq", "Expected ===.", Severity.LOW, IssueCategory.BUG, 12, 12);

        assertThat(merger.merge(List.of(bug, security), List.of(quality), AnalysisMode.SECURITY))
                .extracting(Finding::title)
                .containsExactly("Injection");
    }

    @Test
    void explainModeProducesNoFindings() {
        Issue bug = issue("Off by one", IssueCategory.BUG, Severity.HIGH, 2, 2);

        assertThat(merger.merge(List.of(bug), List.of(), AnalysisMode.EXPLAIN)).isEmpty();
    }

    @Test
    void sortsBySeverityThenLineWithUnlocatedFindingsLast() {
        List<Finding> merged = merger.merge(
                List.of(
                        issue("Low late", IssueCategory.BUG, Severity.LOW, 30, 30),
                        issue("Critical", IssueCategory.SECURITY, Severity.CRITICAL, 12, 12),
                        issue("High unlocated", IssueCategory.BUG, Severity.HIGH, null, null),
                        issue("High early", IssueCategory.BUG, Severity.HIGH, 2, 2)),
                List.of(),
                AnalysisMode.FULL);

        assertThat(merged).extracting(Finding::title)
                .containsExactly("Critical", "High early", "High unlocated", "Low late");
    }

    private static Issue issue(String title, IssueCategory category, Severity severity, Integer start, Integer end) {
        return new Issue(title, category, severity, 0.8, start, end, "AI description", "cause", "impact", "fix", null);
    }

    private static StaticFinding finding(
            String tool, String rule, String message, Severity severity, IssueCategory category, int start, int end) {
        return new StaticFinding(tool, rule, message, severity, category, start, end);
    }
}

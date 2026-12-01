package com.codelens.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.codelens.ai.AiAnalysisResult.Issue;
import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AiResponseParserTest {

    private static final int SOURCE_LINES = 20;

    private final AiResponseParser parser = new AiResponseParser(new ObjectMapper());

    private static final String VALID = """
            {
              "summary": "Looks up a user by name.",
              "purpose": "Fetch one user record.",
              "executionFlow": [
                {"step": 1, "description": "Build the query."},
                {"step": 2, "description": "Run it."}
              ],
              "components": [{"name": "findUser", "description": "Runs the lookup."}],
              "issues": [
                {
                  "title": "Potential SQL injection",
                  "category": "SECURITY",
                  "severity": "CRITICAL",
                  "confidence": 0.95,
                  "startLine": 4,
                  "endLine": 5,
                  "description": "The query is concatenated.",
                  "rootCause": "String concatenation.",
                  "impact": "Data exposure.",
                  "suggestedFix": "Use a prepared statement.",
                  "correctedCode": "String sql = \\"SELECT * FROM users WHERE name = ?\\";"
                }
              ],
              "overallRecommendations": ["Add tests."],
              "correctedSource": "class A {}"
            }
            """;

    @Test
    void parsesACompleteResponse() {
        AiAnalysisResult result = parser.parse(VALID, SOURCE_LINES);

        assertThat(result.summary()).isEqualTo("Looks up a user by name.");
        assertThat(result.purpose()).isEqualTo("Fetch one user record.");
        assertThat(result.executionFlow()).hasSize(2);
        assertThat(result.components()).singleElement()
                .satisfies(component -> assertThat(component.name()).isEqualTo("findUser"));
        assertThat(result.overallRecommendations()).containsExactly("Add tests.");
        assertThat(result.correctedSource()).isEqualTo("class A {}");

        Issue issue = result.issues().get(0);
        assertThat(issue.title()).isEqualTo("Potential SQL injection");
        assertThat(issue.category()).isEqualTo(IssueCategory.SECURITY);
        assertThat(issue.severity()).isEqualTo(Severity.CRITICAL);
        assertThat(issue.confidence()).isEqualTo(0.95);
        assertThat(issue.startLine()).isEqualTo(4);
        assertThat(issue.endLine()).isEqualTo(5);
        assertThat(issue.correctedCode()).contains("name = ?");
    }

    @Test
    void acceptsJsonWrappedInAMarkdownFenceAndProse() {
        String wrapped = "Here is the analysis:\n```json\n" + VALID + "\n```\nLet me know if you need more.";

        assertThat(parser.parse(wrapped, SOURCE_LINES).issues()).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "I cannot help with that.", "[1, 2, 3]", "{\"summary\": \"cut off", "null"})
    void rejectsRepliesThatAreNotAJsonObject(String reply) {
        assertThatThrownBy(() -> parser.parse(reply, SOURCE_LINES))
                .isInstanceOf(InvalidAiResponseException.class);
    }

    @Test
    void rejectsAResponseWithoutASummary() {
        assertThatThrownBy(() -> parser.parse("{\"issues\": []}", SOURCE_LINES))
                .isInstanceOf(InvalidAiResponseException.class)
                .hasMessageContaining("summary");

        assertThatThrownBy(() -> parser.parse("{\"summary\": \"  \", \"issues\": []}", SOURCE_LINES))
                .isInstanceOf(InvalidAiResponseException.class);
    }

    @Test
    void rejectsIssuesThatAreNotAnArray() {
        assertThatThrownBy(() -> parser.parse("{\"summary\": \"ok\", \"issues\": \"none\"}", SOURCE_LINES))
                .isInstanceOf(InvalidAiResponseException.class)
                .hasMessageContaining("issues");
    }

    @Test
    void treatsMissingOptionalSectionsAsEmpty() {
        AiAnalysisResult result = parser.parse("{\"summary\": \"Only a summary.\"}", SOURCE_LINES);

        assertThat(result.purpose()).isNull();
        assertThat(result.executionFlow()).isEmpty();
        assertThat(result.components()).isEmpty();
        assertThat(result.issues()).isEmpty();
        assertThat(result.overallRecommendations()).isEmpty();
        assertThat(result.correctedSource()).isNull();
    }

    @Test
    void dropsIssuesWithoutATitleOrDescriptionButKeepsTheRest() {
        String json = """
                {"summary": "s", "issues": [
                  {"description": "no title"},
                  {"title": "no description"},
                  "not an object",
                  {"title": "Kept", "description": "complete"}
                ]}
                """;

        assertThat(parser.parse(json, SOURCE_LINES).issues())
                .singleElement()
                .satisfies(issue -> assertThat(issue.title()).isEqualTo("Kept"));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 3",      // lines start at 1
            "-2, 1",
            "5, 4",      // end before start
            "19, 21",    // past the end of the file
            "400, 400",
    })
    void discardsLineNumbersOutsideTheSubmittedCodeInsteadOfAdjustingThem(int start, int end) {
        Issue issue = parseIssue("\"startLine\": %d, \"endLine\": %d".formatted(start, end));

        assertThat(issue.startLine()).isNull();
        assertThat(issue.endLine()).isNull();
    }

    @Test
    void keepsNullLinesWhenTheLocationIsUnknown() {
        Issue issue = parseIssue("\"startLine\": null, \"endLine\": null");

        assertThat(issue.startLine()).isNull();
        assertThat(issue.endLine()).isNull();
    }

    @Test
    void usesASingleLineWhenOnlyOneBoundIsGiven() {
        Issue issue = parseIssue("\"startLine\": 7");

        assertThat(issue.startLine()).isEqualTo(7);
        assertThat(issue.endLine()).isEqualTo(7);
    }

    @Test
    void rejectsFractionalLineNumbers() {
        Issue issue = parseIssue("\"startLine\": 3.5, \"endLine\": 4");

        // 3.5 is unusable, so the range collapses to the one valid bound.
        assertThat(issue.startLine()).isEqualTo(4);
        assertThat(issue.endLine()).isEqualTo(4);
    }

    @ParameterizedTest
    @CsvSource({
            "0.4, 0.4",
            "1.7, 0.017",   // read as 1.7 percent
            "85, 0.85",     // percentage scale
            "-3, 0.0",
            "5000, 1.0",
    })
    void normalizesConfidenceIntoTheUnitRange(String raw, double expected) {
        assertThat(parseIssue("\"confidence\": " + raw).confidence())
                .isCloseTo(expected, org.assertj.core.data.Offset.offset(1e-9));
    }

    @Test
    void defaultsConfidenceWhenMissingOrNotANumber() {
        assertThat(parseIssue("\"severity\": \"LOW\"").confidence()).isEqualTo(0.5);
        assertThat(parseIssue("\"confidence\": \"very sure\"").confidence()).isEqualTo(0.5);
        assertThat(parseIssue("\"confidence\": \"90%\"").confidence()).isEqualTo(0.9);
    }

    @ParameterizedTest
    @CsvSource({
            "security, SECURITY",
            "Resource Management, RESOURCE_MANAGEMENT",
            "type-safety, TYPE_SAFETY",
            "VULNERABILITY, SECURITY",
            "something new, BUG",
    })
    void mapsCategoryVariantsAndFallsBackToBug(String raw, IssueCategory expected) {
        assertThat(parseIssue("\"category\": \"" + raw + "\"").category()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "critical, CRITICAL",
            "Major, HIGH",
            "warning, MEDIUM",
            "unknown-level, MEDIUM",
    })
    void mapsSeverityVariantsAndFallsBackToMedium(String raw, Severity expected) {
        assertThat(parseIssue("\"severity\": \"" + raw + "\"").severity()).isEqualTo(expected);
    }

    @Test
    void renumbersExecutionFlowSequentially() {
        String json = """
                {"summary": "s", "executionFlow": [
                  {"step": 7, "description": "first"},
                  {"step": 7, "description": "second"},
                  {"step": 1},
                  "third"
                ]}
                """;

        assertThat(parser.parse(json, SOURCE_LINES).executionFlow())
                .extracting(AiAnalysisResult.FlowStep::step, AiAnalysisResult.FlowStep::description)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "first"),
                        org.assertj.core.groups.Tuple.tuple(2, "second"),
                        org.assertj.core.groups.Tuple.tuple(3, "third"));
    }

    @Test
    void stripsCodeFencesFromCorrectedCodeAndKeepsIndentation() {
        Issue issue = parseIssue("\"correctedCode\": \"```java\\n    if (a.equals(b)) {\\n        run();\\n    }\\n```\"");

        assertThat(issue.correctedCode()).isEqualTo("    if (a.equals(b)) {\n        run();\n    }");
    }

    @Test
    void treatsBlankCorrectedCodeAsAbsent() {
        assertThat(parseIssue("\"correctedCode\": \"   \"").correctedCode()).isNull();
    }

    @Test
    void truncatesOverlongText() {
        String longTitle = "x".repeat(1_000);
        String json = "{\"summary\": \"s\", \"issues\": [{\"title\": \"%s\", \"description\": \"d\"}]}".formatted(longTitle);

        assertThat(parser.parse(json, SOURCE_LINES).issues().get(0).title()).hasSize(300);
    }

    private Issue parseIssue(String extraFields) {
        String json = "{\"summary\": \"s\", \"issues\": [{\"title\": \"T\", \"description\": \"D\", %s}]}"
                .formatted(extraFields);
        return parser.parse(json, SOURCE_LINES).issues().get(0);
    }
}

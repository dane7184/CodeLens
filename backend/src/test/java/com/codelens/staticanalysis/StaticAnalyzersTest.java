package com.codelens.staticanalysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.staticanalysis.ProcessRunner.ProcessResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The external tools are replaced by a fake process runner, so neither needs to be installed. */
class StaticAnalyzersTest {

    private static final String SEMGREP_OUTPUT = """
            {"results": [
              {"check_id": "tmp.rules.codelens.java.sql-string-concatenation",
               "path": "input.java", "start": {"line": 4, "col": 9}, "end": {"line": 5, "col": 30},
               "extra": {"message": "SQL statement built by concatenation.", "severity": "ERROR",
                         "metadata": {"codelens_severity": "CRITICAL", "codelens_category": "SECURITY"}}},
              {"check_id": "java.lang.correctness.some-registry-rule",
               "path": "input.java", "start": {"line": 9}, "end": {"line": 9},
               "extra": {"message": "Registry finding.", "severity": "WARNING",
                         "metadata": {"category": "correctness"}}},
              {"check_id": "empty-message", "start": {"line": 1}, "end": {"line": 1}, "extra": {"message": ""}}
            ], "errors": []}
            """;

    private static final String ESLINT_OUTPUT = """
            [{"filePath": "input.tsx", "messages": [
              {"ruleId": "no-eval", "severity": 2, "message": "eval can be harmful.", "line": 3, "endLine": 3},
              {"ruleId": "@typescript-eslint/no-explicit-any", "severity": 1, "message": "Unexpected any.", "line": 7},
              {"ruleId": "some-unmapped-rule", "severity": 2, "message": "Unmapped.", "line": 8, "endLine": 9},
              {"ruleId": null, "fatal": true, "severity": 2, "message": "Parsing error: Unexpected token", "line": 1}
            ]}]
            """;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void semgrepMapsResultsAndUsesBundledSeverityMetadata() {
        SemgrepAnalyzer analyzer = new SemgrepAnalyzer(new FakeRunner(SEMGREP_OUTPUT, 1), objectMapper, properties());

        List<StaticFinding> findings = analyzer.analyze(Language.JAVA, "class A {}");

        assertThat(findings).hasSize(2);
        assertThat(findings.get(0)).isEqualTo(new StaticFinding(
                "semgrep", "codelens.java.sql-string-concatenation", "SQL statement built by concatenation.",
                Severity.CRITICAL, IssueCategory.SECURITY, 4, 5));
        // Registry rules without CodeLens metadata fall back to the generic mapping.
        assertThat(findings.get(1).severity()).isEqualTo(Severity.MEDIUM);
        assertThat(findings.get(1).category()).isEqualTo(IssueCategory.BUG);
    }

    @Test
    void semgrepWritesTheCodeToATemporaryFileAndRemovesItAfterwards() {
        FakeRunner runner = new FakeRunner("{\"results\": []}", 0);
        SemgrepAnalyzer analyzer = new SemgrepAnalyzer(runner, objectMapper, properties());

        assertThat(analyzer.analyze(Language.PYTHON, "print('hi')")).isEmpty();

        List<String> command = runner.commands.get(0);
        assertThat(command).startsWith("semgrep", "scan", "--json").contains("--metrics=off", "--config");
        Path input = Path.of(command.get(command.size() - 1));
        assertThat(input.getFileName().toString()).isEqualTo("input.py");
        assertThat(runner.inputExistedDuringRun).isTrue();
        assertThat(Files.exists(input)).isFalse();
        assertThat(Files.exists(input.getParent())).isFalse();
    }

    @Test
    void semgrepFailsOnErrorExitCodesAndGarbageOutput() {
        assertThatThrownBy(() -> new SemgrepAnalyzer(new FakeRunner("", 2), objectMapper, properties())
                .analyze(Language.JAVA, "class A {}"))
                .isInstanceOf(StaticAnalysisException.class);
        assertThatThrownBy(() -> new SemgrepAnalyzer(new FakeRunner("not json", 0), objectMapper, properties())
                .analyze(Language.JAVA, "class A {}"))
                .isInstanceOf(StaticAnalysisException.class);
    }

    @Test
    void semgrepDoesNotClaimSql() {
        SemgrepAnalyzer analyzer = new SemgrepAnalyzer(new FakeRunner("{}", 0), objectMapper, properties());

        assertThat(analyzer.supports(Language.SQL)).isFalse();
        assertThat(analyzer.supports(Language.PYTHON)).isTrue();
    }

    @Test
    void eslintMapsRulesAndSkipsParseErrors() {
        EslintAnalyzer analyzer = new EslintAnalyzer(new FakeRunner(ESLINT_OUTPUT, 1), objectMapper, properties());

        List<StaticFinding> findings = analyzer.analyze(Language.TYPESCRIPT, "eval(x)");

        assertThat(findings).extracting(StaticFinding::ruleId)
                .containsExactly("no-eval", "@typescript-eslint/no-explicit-any", "some-unmapped-rule");
        assertThat(findings.get(0).severity()).isEqualTo(Severity.HIGH);
        assertThat(findings.get(0).category()).isEqualTo(IssueCategory.SECURITY);
        assertThat(findings.get(1).category()).isEqualTo(IssueCategory.TYPE_SAFETY);
        assertThat(findings.get(1).endLine()).isEqualTo(7);
        // Unmapped rules use the ESLint level and a neutral category.
        assertThat(findings.get(2).severity()).isEqualTo(Severity.MEDIUM);
        assertThat(findings.get(2).category()).isEqualTo(IssueCategory.CODE_QUALITY);
        assertThat(findings.get(2).endLine()).isEqualTo(9);
    }

    @Test
    void eslintPassesTheCodeOnStdinWithAFixedConfig() {
        FakeRunner runner = new FakeRunner("[]", 0);
        EslintAnalyzer analyzer = new EslintAnalyzer(runner, objectMapper, properties());

        analyzer.analyze(Language.JAVASCRIPT, "const a = 1;");

        assertThat(runner.stdin).isEqualTo("const a = 1;");
        assertThat(runner.commands.get(0))
                .contains("--stdin", "input.jsx", "--config")
                // The submitted code is never part of the command line.
                .noneMatch(argument -> argument.contains("const a = 1;"));
    }

    @Test
    void eslintOnlySupportsJavaScriptAndTypeScript() {
        EslintAnalyzer analyzer = new EslintAnalyzer(new FakeRunner("[]", 0), objectMapper, properties());

        assertThat(analyzer.supports(Language.JAVASCRIPT)).isTrue();
        assertThat(analyzer.supports(Language.TYPESCRIPT)).isTrue();
        assertThat(analyzer.supports(Language.JAVA)).isFalse();
    }

    @Test
    void serviceSkipsUnavailableAnalyzersAndSurvivesAFailingOne() {
        StaticFinding high = new StaticFinding("ok", "r1", "m", Severity.HIGH, IssueCategory.BUG, 9, 9);
        StaticFinding critical = new StaticFinding("ok", "r2", "m", Severity.CRITICAL, IssueCategory.SECURITY, 20, 20);
        StaticAnalysisService service = new StaticAnalysisService(
                List.of(
                        new StubAnalyzer("ok", true, List.of(high, critical), null),
                        new StubAnalyzer("missing", false, List.of(), null),
                        new StubAnalyzer("broken", true, List.of(), new StaticAnalysisException("boom"))),
                properties());

        StaticAnalysisReport report = service.analyze(Language.JAVA, "class A {}");

        assertThat(report.findings()).containsExactly(critical, high);
        assertThat(report.toolsRun()).containsExactly("ok");
        assertThat(report.toolsFailed()).containsExactly("broken");
        assertThat(service.availableAnalyzers()).containsExactly("ok", "broken");
    }

    private static CodeLensProperties properties() {
        var staticAnalysis = new CodeLensProperties.StaticAnalysis(
                true, Duration.ofSeconds(5), 50,
                new CodeLensProperties.Semgrep(true, "semgrep", List.of()),
                new CodeLensProperties.Eslint(true, "node", "tools/eslint"));
        return new CodeLensProperties(null, null, null, staticAnalysis, null);
    }

    private static final class FakeRunner implements ProcessRunner {
        private final String stdout;
        private final int exitCode;
        private final List<List<String>> commands = new ArrayList<>();
        private String stdin;
        private boolean inputExistedDuringRun;

        private FakeRunner(String stdout, int exitCode) {
            this.stdout = stdout;
            this.exitCode = exitCode;
        }

        @Override
        public ProcessResult run(List<String> command, Path workingDirectory, String stdin, Duration timeout) {
            commands.add(command);
            this.stdin = stdin;
            this.inputExistedDuringRun = Files.exists(Path.of(command.get(command.size() - 1)));
            return new ProcessResult(exitCode, stdout, "");
        }
    }

    private record StubAnalyzer(String name, boolean isAvailable, List<StaticFinding> findings, RuntimeException failure)
            implements StaticAnalyzer {

        @Override
        public boolean supports(Language language) {
            return true;
        }

        @Override
        public List<StaticFinding> analyze(Language language, String sourceCode) {
            if (failure != null) {
                throw failure;
            }
            return findings;
        }
    }
}

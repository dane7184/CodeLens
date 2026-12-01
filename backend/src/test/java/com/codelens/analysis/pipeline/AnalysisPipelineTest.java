package com.codelens.analysis.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.codelens.ai.AiAnalysisRequest;
import com.codelens.ai.AiAnalysisResult;
import com.codelens.ai.AiAnalyzer;
import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.AnalysisStage;
import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.common.error.ApiException;
import com.codelens.staticanalysis.StaticAnalysisReport;
import com.codelens.staticanalysis.StaticAnalysisService;
import com.codelens.staticanalysis.StaticFinding;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AnalysisPipelineTest {

    private static final String SOURCE = """
            public class Users {
                public User find(String name) {
                    String sql = "SELECT * FROM users WHERE name = '" + name + "'";
                    return jdbc.query(sql);
                }
            }
            """;

    private StaticAnalysisService staticAnalysis;
    private AiAnalyzer aiAnalyzer;
    private AnalysisPipeline pipeline;

    @BeforeEach
    void setUp() {
        staticAnalysis = mock(StaticAnalysisService.class);
        aiAnalyzer = mock(AiAnalyzer.class);
        var analysisSettings = new CodeLensProperties.Analysis(50_000, 1_500, 2, 10, null);
        var properties = new CodeLensProperties(null, analysisSettings, null, null, null);
        pipeline = new AnalysisPipeline(
                new SourceValidator(properties), new LanguageDetector(), staticAnalysis, aiAnalyzer,
                new FindingMerger());
    }

    @Test
    void runsStagesInOrderAndMergesBothSources() {
        StaticFinding toolFinding = new StaticFinding(
                "semgrep", "codelens.java.sql-string-concatenation", "SQL built by concatenation.",
                Severity.CRITICAL, IssueCategory.SECURITY, 3, 3);
        when(staticAnalysis.analyze(any(), any()))
                .thenReturn(new StaticAnalysisReport(List.of(toolFinding), List.of("semgrep"), List.of()));
        when(aiAnalyzer.analyze(any())).thenReturn(outcome(
                List.of(issue("Potential SQL injection", IssueCategory.SECURITY, 3)),
                "public class Users { /* fixed */ }"));

        List<AnalysisStage> stages = new ArrayList<>();
        PipelineResult result = pipeline.run(request(AnalysisMode.FULL, SOURCE), stages::add);

        assertThat(stages).containsExactly(
                AnalysisStage.VALIDATING, AnalysisStage.STATIC_ANALYSIS, AnalysisStage.AI_ANALYSIS,
                AnalysisStage.MERGING);
        assertThat(result.findings()).singleElement()
                .satisfies(finding -> assertThat(finding.sourceType()).isEqualTo(SourceType.MERGED));
        assertThat(result.staticTools()).containsExactly("semgrep");
        assertThat(result.llmProvider()).isEqualTo("mock");
        assertThat(result.correctedCode()).contains("fixed");
        assertThat(result.explanation().warnings()).isEmpty();

        // The model receives the tool findings as input.
        ArgumentCaptor<AiAnalysisRequest> captor = ArgumentCaptor.forClass(AiAnalysisRequest.class);
        verify(aiAnalyzer).analyze(captor.capture());
        assertThat(captor.getValue().staticFindings()).containsExactly(toolFinding);
    }

    @Test
    void explainModeSkipsStaticAnalysisAndReturnsNoFindingsOrFix() {
        when(aiAnalyzer.analyze(any())).thenReturn(outcome(
                List.of(issue("Should be ignored", IssueCategory.BUG, 3)), "rewritten"));

        List<AnalysisStage> stages = new ArrayList<>();
        PipelineResult result = pipeline.run(request(AnalysisMode.EXPLAIN, SOURCE), stages::add);

        verify(staticAnalysis, never()).analyze(any(), any());
        assertThat(stages).doesNotContain(AnalysisStage.STATIC_ANALYSIS);
        assertThat(result.findings()).isEmpty();
        assertThat(result.correctedCode()).isNull();
        assertThat(result.summary()).isEqualTo("A summary.");
    }

    @Test
    void rejectsInvalidSourceBeforeAnyAnalyzerRuns() {
        assertThatThrownBy(() -> pipeline.run(request(AnalysisMode.FULL, "   \n  "), StageListener.NONE))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("SOURCE_EMPTY"));

        verify(staticAnalysis, never()).analyze(any(), any());
        verify(aiAnalyzer, never()).analyze(any());
    }

    @Test
    void warnsWhenTheCodeDoesNotLookLikeTheSelectedLanguage() {
        when(staticAnalysis.analyze(any(), any())).thenReturn(StaticAnalysisReport.empty());
        when(aiAnalyzer.analyze(any())).thenReturn(outcome(List.of(), null));
        String python = "import os\n\ndef main():\n    print(os.getcwd())\n\nif __name__ == '__main__':\n    main()\n";

        PipelineResult result = pipeline.run(
                new PipelineRequest(Language.JAVA, AnalysisMode.FULL, AnalysisDepth.STANDARD, python),
                StageListener.NONE);

        assertThat(result.explanation().warnings())
                .singleElement()
                .satisfies(warning -> assertThat(warning).contains("looks like Python").contains("analyzed as Java"));
    }

    @Test
    void reportsFailedStaticAnalyzersAsWarningsAndStillCompletes() {
        when(staticAnalysis.analyze(any(), any()))
                .thenReturn(new StaticAnalysisReport(List.of(), List.of(), List.of("semgrep")));
        when(aiAnalyzer.analyze(any())).thenReturn(outcome(List.of(), null));

        PipelineResult result = pipeline.run(request(AnalysisMode.BUGS, SOURCE), StageListener.NONE);

        assertThat(result.explanation().warnings())
                .singleElement()
                .satisfies(warning -> assertThat(warning).contains("semgrep"));
        assertThat(result.staticTools()).isEmpty();
    }

    @Test
    void dropsACorrectedVersionThatIsIdenticalToTheInput() {
        when(staticAnalysis.analyze(any(), any())).thenReturn(StaticAnalysisReport.empty());
        when(aiAnalyzer.analyze(any())).thenReturn(outcome(List.of(), SOURCE));

        assertThat(pipeline.run(request(AnalysisMode.FULL, SOURCE), StageListener.NONE).correctedCode()).isNull();
    }

    @Test
    void keepsTheOriginalsTrailingNewlineOnTheCorrectedVersion() {
        when(staticAnalysis.analyze(any(), any())).thenReturn(StaticAnalysisReport.empty());
        when(aiAnalyzer.analyze(any())).thenReturn(outcome(List.of(), "public class Users { /* fixed */ }"));

        assertThat(pipeline.run(request(AnalysisMode.FULL, SOURCE), StageListener.NONE).correctedCode())
                .isEqualTo("public class Users { /* fixed */ }\n");
    }

    @Test
    void normalizesWindowsLineEndingsBeforeAnalysis() {
        when(staticAnalysis.analyze(any(), any())).thenReturn(StaticAnalysisReport.empty());
        when(aiAnalyzer.analyze(any())).thenReturn(outcome(List.of(), null));

        pipeline.run(request(AnalysisMode.FULL, SOURCE.replace("\n", "\r\n")), StageListener.NONE);

        ArgumentCaptor<AiAnalysisRequest> captor = ArgumentCaptor.forClass(AiAnalysisRequest.class);
        verify(aiAnalyzer).analyze(captor.capture());
        assertThat(captor.getValue().sourceCode()).doesNotContain("\r").isEqualTo(SOURCE);
    }

    private static PipelineRequest request(AnalysisMode mode, String source) {
        return new PipelineRequest(Language.JAVA, mode, AnalysisDepth.STANDARD, source);
    }

    private static AiAnalysisResult.Issue issue(String title, IssueCategory category, int line) {
        return new AiAnalysisResult.Issue(
                title, category, Severity.HIGH, 0.9, line, line, "description", "cause", "impact", "fix", null);
    }

    private static AiAnalyzer.Outcome outcome(List<AiAnalysisResult.Issue> issues, String correctedSource) {
        AiAnalysisResult result = new AiAnalysisResult(
                "A summary.", "A purpose.",
                List.of(new AiAnalysisResult.FlowStep(1, "Builds a query.")),
                List.of(new AiAnalysisResult.Component("find", "Looks up a user.")),
                issues, List.of("Add tests."), correctedSource);
        return new AiAnalyzer.Outcome(result, "mock", "mock-model");
    }
}

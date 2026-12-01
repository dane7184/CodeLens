package com.codelens.evaluation;

import com.codelens.ai.LlmException;
import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.pipeline.AnalysisPipeline;
import com.codelens.analysis.pipeline.Finding;
import com.codelens.analysis.pipeline.PipelineRequest;
import com.codelens.analysis.pipeline.PipelineResult;
import com.codelens.analysis.pipeline.StageListener;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.common.error.ApiException;
import com.codelens.evaluation.EvaluationCaseResult.Outcome;
import com.codelens.evaluation.EvaluationMatcher.CaseEvaluation;
import com.codelens.evaluation.dto.CaseResultResponse.ReportedFinding;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs the benchmark. Every case goes through the same {@link AnalysisPipeline}
 * as a user submission, in full-analysis mode at standard depth, so the numbers
 * describe the product as users experience it. The same dataset, settings and
 * matching rules are used each time, which makes runs comparable.
 */
@Component
public class EvaluationRunner {

    private static final Logger log = LoggerFactory.getLogger(EvaluationRunner.class);

    private final AnalysisPipeline pipeline;
    private final EvaluationStore store;
    private final ObjectMapper objectMapper;
    private final boolean validateFixes;

    public EvaluationRunner(
            AnalysisPipeline pipeline, EvaluationStore store, ObjectMapper objectMapper, CodeLensProperties properties) {
        this.pipeline = pipeline;
        this.store = store;
        this.objectMapper = objectMapper;
        this.validateFixes = properties.evaluation().validateFixes();
    }

    public void run(UUID runId) {
        try {
            List<EvaluationDataset> cases = store.datasets();
            TreeSet<String> staticTools = new TreeSet<>();
            for (EvaluationDataset dataset : cases) {
                EvaluationCaseResult result = evaluateCase(runId, dataset, staticTools);
                store.recordCase(runId, result);
            }
            store.complete(runId, String.join(",", staticTools));
            log.info("Evaluation run {} completed", runId);
        } catch (RuntimeException ex) {
            log.error("Evaluation run {} failed", runId, ex);
            store.fail(runId, "The evaluation run could not be completed.");
        }
    }

    EvaluationCaseResult evaluateCase(UUID runId, EvaluationDataset dataset, TreeSet<String> staticTools) {
        EvaluationCaseResult result = new EvaluationCaseResult(runId, dataset.getId(), dataset.getSortOrder());
        long started = System.nanoTime();
        try {
            PipelineResult analysis = pipeline.run(
                    new PipelineRequest(
                            dataset.getLanguage(), AnalysisMode.FULL, AnalysisDepth.STANDARD, dataset.getSourceCode()),
                    StageListener.NONE);
            staticTools.addAll(analysis.staticTools());

            CaseEvaluation evaluation = EvaluationMatcher.evaluate(
                    dataset, read(dataset.getMatchRules(), MatchRules.class), analysis.findings());
            result.setReportedIssues(analysis.findings().size());
            result.setFalsePositives(evaluation.falsePositives());
            result.setFindings(write(evaluation));

            if (evaluation.detected()) {
                Finding matched = evaluation.matched();
                result.setOutcome(Outcome.DETECTED);
                result.setMatchedTitle(matched.title());
                result.setMatchedStart(matched.startLine());
                result.setMatchedEnd(matched.endLine());
                result.setMatchedSource(matched.sourceType().name());
                if (validateFixes) {
                    FixValidator.Result fix = FixValidator.validate(
                            read(dataset.getFixChecks(), FixChecks.class),
                            Arrays.asList(matched.correctedCode(), analysis.correctedCode()));
                    result.setFixValidated(fix.validated());
                    result.setFixNote(fix.note());
                }
            } else {
                result.setOutcome(Outcome.MISSED);
            }
        } catch (LlmException ex) {
            log.warn("Evaluation case {} failed in the AI step: {}", dataset.getId(), ex.getMessage());
            result.setOutcome(Outcome.ERROR);
            result.setErrorMessage(ex.userMessage());
        } catch (ApiException ex) {
            result.setOutcome(Outcome.ERROR);
            result.setErrorMessage(ex.getMessage());
        }
        result.setDurationMs((System.nanoTime() - started) / 1_000_000);
        return result;
    }

    private String write(CaseEvaluation evaluation) {
        List<ReportedFinding> findings = evaluation.findings().stream()
                .map(item -> new ReportedFinding(
                        item.finding().title(),
                        item.finding().category().name(),
                        item.finding().severity().name(),
                        item.finding().startLine(),
                        item.finding().endLine(),
                        item.finding().sourceType().name(),
                        item.classification().name()))
                .toList();
        try {
            return objectMapper.writeValueAsString(findings);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize evaluation findings", ex);
        }
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Stored evaluation rules are not valid JSON", ex);
        }
    }
}

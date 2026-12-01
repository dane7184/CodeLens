package com.codelens.evaluation;

import com.codelens.common.error.ApiException;
import com.codelens.evaluation.EvaluationCaseResult.Outcome;
import com.codelens.evaluation.dto.CaseResultResponse;
import com.codelens.evaluation.dto.CaseResultResponse.ReportedFinding;
import com.codelens.evaluation.dto.RunResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Database access for evaluation runs, in short transactions around the long-running work. */
@Service
public class EvaluationStore {

    private static final int MAX_RUNS_LISTED = 20;

    private final EvaluationRunRepository runs;
    private final EvaluationCaseResultRepository caseResults;
    private final EvaluationDatasetRepository datasets;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public EvaluationStore(
            EvaluationRunRepository runs,
            EvaluationCaseResultRepository caseResults,
            EvaluationDatasetRepository datasets,
            ObjectMapper objectMapper,
            Clock clock) {
        this.runs = runs;
        this.caseResults = caseResults;
        this.datasets = datasets;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<EvaluationDataset> datasets() {
        return datasets.findAllByOrderBySortOrderAsc();
    }

    /** Creates a run, or fails when another one is still in progress. */
    @Transactional
    public RunResponse start(UUID userId, String llmProvider, String llmModel) {
        if (runs.existsByStatus(EvaluationRun.Status.RUNNING)) {
            throw ApiException.conflict("EVALUATION_ALREADY_RUNNING",
                    "An evaluation run is already in progress. Wait for it to finish.");
        }
        int total = (int) datasets.count();
        if (total == 0) {
            throw ApiException.unprocessable("EVALUATION_DATASET_EMPTY", "The evaluation dataset is empty.");
        }
        EvaluationRun run = runs.save(new EvaluationRun(userId, total, llmProvider, llmModel, clock.instant()));
        return RunResponse.from(run, List.of());
    }

    /** Saves one case and refreshes the run's running totals, so progress is visible while it runs. */
    @Transactional
    public void recordCase(UUID runId, EvaluationCaseResult result) {
        caseResults.save(result);
        runs.findById(runId).ifPresent(run -> applyTotals(run, caseResults.findByRunIdOrderBySortOrderAsc(runId)));
    }

    @Transactional
    public void complete(UUID runId, String staticTools) {
        runs.findById(runId).ifPresent(run -> {
            applyTotals(run, caseResults.findByRunIdOrderBySortOrderAsc(runId));
            run.setStaticTools(staticTools);
            run.setStatus(EvaluationRun.Status.COMPLETED);
            run.setCompletedAt(clock.instant());
        });
    }

    @Transactional
    public void fail(UUID runId, String message) {
        runs.findById(runId).ifPresent(run -> {
            run.setStatus(EvaluationRun.Status.FAILED);
            run.setErrorMessage(message);
            run.setCompletedAt(clock.instant());
        });
    }

    @Transactional(readOnly = true)
    public List<RunResponse> recentRuns() {
        return runs.findAllByOrderByCreatedAtDesc(PageRequest.of(0, MAX_RUNS_LISTED)).stream()
                .map(run -> RunResponse.from(run, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public RunResponse run(UUID runId) {
        EvaluationRun run = runs.findById(runId).orElseThrow(() -> ApiException.notFound("Evaluation run"));
        Map<String, EvaluationDataset> byId = datasets.findAll().stream()
                .collect(Collectors.toMap(EvaluationDataset::getId, Function.identity()));
        List<CaseResultResponse> cases = caseResults.findByRunIdOrderBySortOrderAsc(runId).stream()
                .filter(result -> byId.containsKey(result.getDatasetId()))
                .map(result -> toResponse(result, byId.get(result.getDatasetId())))
                .toList();
        return RunResponse.from(run, cases);
    }

    /** A run left in progress by a previous process can never finish. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void failInterrupted() {
        runs.failRunning(
                EvaluationRun.Status.RUNNING,
                EvaluationRun.Status.FAILED,
                "The run was interrupted by a server restart.",
                clock.instant());
    }

    private static void applyTotals(EvaluationRun run, List<EvaluationCaseResult> results) {
        int truePositives = 0;
        int falseNegatives = 0;
        int falsePositives = 0;
        int fixesAttempted = 0;
        int fixesValidated = 0;
        for (EvaluationCaseResult result : results) {
            if (result.getOutcome() == Outcome.DETECTED) {
                truePositives++;
            } else {
                // A missed issue and an analysis that errored both leave the issue unreported.
                falseNegatives++;
            }
            falsePositives += result.getFalsePositives();
            if (result.getFixValidated() != null) {
                fixesAttempted++;
                if (result.getFixValidated()) {
                    fixesValidated++;
                }
            }
        }
        EvaluationMetrics metrics = EvaluationMetrics.of(truePositives, falsePositives, falseNegatives);
        run.setCompletedCases(results.size());
        run.setTruePositives(truePositives);
        run.setFalsePositives(falsePositives);
        run.setFalseNegatives(falseNegatives);
        run.setDetectionRate(metrics.detectionRate());
        run.setPrecision(metrics.precision());
        run.setF1Score(metrics.f1Score());
        run.setFixesAttempted(fixesAttempted);
        run.setFixesValidated(fixesValidated);
        run.setFixValidationRate(EvaluationMetrics.fixValidationRate(fixesValidated, fixesAttempted));
    }

    private CaseResultResponse toResponse(EvaluationCaseResult result, EvaluationDataset dataset) {
        return new CaseResultResponse(
                dataset.getId(),
                dataset.getTitle(),
                dataset.getLanguage(),
                dataset.getCategory(),
                dataset.getSeverity(),
                dataset.getExpectedStartLine(),
                dataset.getExpectedEndLine(),
                dataset.getExpectedIssue(),
                result.getOutcome(),
                result.getReportedIssues(),
                result.getFalsePositives(),
                result.getMatchedTitle(),
                result.getMatchedStart(),
                result.getMatchedEnd(),
                result.getMatchedSource(),
                result.getFixValidated(),
                result.getFixNote(),
                readFindings(result.getFindings()),
                result.getErrorMessage(),
                result.getDurationMs());
    }

    private List<ReportedFinding> readFindings(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() { });
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }
}

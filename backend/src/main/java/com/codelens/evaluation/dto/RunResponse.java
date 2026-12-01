package com.codelens.evaluation.dto;

import com.codelens.ai.provider.DemoLlmProvider;
import com.codelens.evaluation.EvaluationRun;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * @param cases null in list responses; present when a single run is requested
 */
public record RunResponse(
        UUID id,
        EvaluationRun.Status status,
        int totalCases,
        int completedCases,
        int truePositives,
        int falsePositives,
        int falseNegatives,
        Double detectionRate,
        Double precision,
        Double f1Score,
        int fixesAttempted,
        int fixesValidated,
        Double fixValidationRate,
        String llmProvider,
        String llmModel,
        boolean demoProvider,
        List<String> staticTools,
        String errorMessage,
        Instant createdAt,
        Instant completedAt,
        List<CaseResultResponse> cases) {

    public static RunResponse from(EvaluationRun run, List<CaseResultResponse> cases) {
        String tools = run.getStaticTools();
        return new RunResponse(
                run.getId(),
                run.getStatus(),
                run.getTotalCases(),
                run.getCompletedCases(),
                run.getTruePositives(),
                run.getFalsePositives(),
                run.getFalseNegatives(),
                run.getDetectionRate(),
                run.getPrecision(),
                run.getF1Score(),
                run.getFixesAttempted(),
                run.getFixesValidated(),
                run.getFixValidationRate(),
                run.getLlmProvider(),
                run.getLlmModel(),
                DemoLlmProvider.NAME.equals(run.getLlmProvider()),
                tools == null || tools.isBlank() ? List.of() : Arrays.asList(tools.split(",")),
                run.getErrorMessage(),
                run.getCreatedAt(),
                run.getCompletedAt(),
                cases);
    }
}

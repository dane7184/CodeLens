package com.codelens.evaluation;

import com.codelens.auth.AuthenticatedUser;
import com.codelens.common.api.ApiResponse;
import com.codelens.evaluation.dto.DatasetResponse;
import com.codelens.evaluation.dto.RunResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The benchmark measures the analyzer itself, so the dataset and run results
 * are shared by all signed-in users rather than owned by one.
 */
@RestController
@RequestMapping("/api/v1/evaluations")
public class EvaluationController {

    private final EvaluationService evaluationService;

    public EvaluationController(EvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @GetMapping("/datasets")
    public ApiResponse<List<DatasetResponse>> datasets() {
        return ApiResponse.ok(evaluationService.datasets());
    }

    /** Starts a run and returns 202. Poll {@code GET /runs/{id}} for progress and results. */
    @PostMapping("/run")
    public ResponseEntity<ApiResponse<RunResponse>> start(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(evaluationService.start(user)));
    }

    @GetMapping("/runs")
    public ApiResponse<List<RunResponse>> runs() {
        return ApiResponse.ok(evaluationService.runs());
    }

    @GetMapping("/runs/{id}")
    public ApiResponse<RunResponse> run(@PathVariable UUID id) {
        return ApiResponse.ok(evaluationService.run(id));
    }
}

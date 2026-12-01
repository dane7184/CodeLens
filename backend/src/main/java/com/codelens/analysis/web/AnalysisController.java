package com.codelens.analysis.web;

import com.codelens.analysis.AnalysisService;
import com.codelens.analysis.dto.AnalysisDetailResponse;
import com.codelens.analysis.dto.CreateAnalysisRequest;
import com.codelens.auth.AuthenticatedUser;
import com.codelens.common.api.ApiResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analyses")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    /**
     * Accepts the code and returns 202 with the pending analysis. Poll
     * {@code GET /api/v1/analyses/{id}} until its status is COMPLETED or FAILED.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<AnalysisDetailResponse>> create(
            @AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody CreateAnalysisRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(analysisService.submit(user, request)));
    }

    @GetMapping("/{id}")
    public ApiResponse<AnalysisDetailResponse> get(
            @AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return ApiResponse.ok(analysisService.get(user, id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        analysisService.delete(user, id);
        return ApiResponse.ok(null);
    }
}

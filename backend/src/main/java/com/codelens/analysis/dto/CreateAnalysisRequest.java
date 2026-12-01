package com.codelens.analysis.dto;

import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.Language;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * The configured limit on source size is checked by the pipeline's validator;
 * the bound here is a hard ceiling that stops absurd payloads early.
 */
public record CreateAnalysisRequest(
        @NotBlank(message = "Enter some code to analyze.")
        @Size(max = 500_000, message = "The code is too long.")
        String sourceCode,

        @NotNull(message = "Select a programming language.")
        Language language,

        @NotNull(message = "Select an analysis mode.")
        AnalysisMode mode,

        AnalysisDepth depth,

        @Size(max = 120, message = "The title must be at most 120 characters.")
        String title) {

    public AnalysisDepth depthOrDefault() {
        return depth != null ? depth : AnalysisDepth.STANDARD;
    }
}

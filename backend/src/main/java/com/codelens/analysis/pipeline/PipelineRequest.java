package com.codelens.analysis.pipeline;

import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.Language;

public record PipelineRequest(Language language, AnalysisMode mode, AnalysisDepth depth, String sourceCode) {
}

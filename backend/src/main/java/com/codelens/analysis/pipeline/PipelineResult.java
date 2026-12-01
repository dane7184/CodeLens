package com.codelens.analysis.pipeline;

import java.util.List;

public record PipelineResult(
        String summary,
        Explanation explanation,
        List<Finding> findings,
        String correctedCode,
        String llmProvider,
        String llmModel,
        List<String> staticTools) {
}

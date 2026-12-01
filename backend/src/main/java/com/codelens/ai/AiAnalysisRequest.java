package com.codelens.ai;

import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.Language;
import com.codelens.staticanalysis.StaticFinding;
import java.util.List;

public record AiAnalysisRequest(
        Language language,
        AnalysisMode mode,
        AnalysisDepth depth,
        String sourceCode,
        List<StaticFinding> staticFindings) {
}

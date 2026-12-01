package com.codelens.analysis;

import com.codelens.ai.provider.DemoLlmProvider;
import com.codelens.analysis.dto.AnalysisDetailResponse;
import com.codelens.analysis.dto.AnalysisSummaryResponse;
import com.codelens.analysis.dto.IssueResponse;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.persistence.Analysis;
import com.codelens.analysis.pipeline.Explanation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class AnalysisMapper {

    private static final Logger log = LoggerFactory.getLogger(AnalysisMapper.class);
    private static final int LIST_SUMMARY_LENGTH = 220;

    private final ObjectMapper objectMapper;

    public AnalysisMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Must be called inside a transaction: it reads the lazy issue collection. */
    public AnalysisDetailResponse toDetail(Analysis analysis) {
        List<IssueResponse> issues = analysis.getIssues().stream().map(IssueResponse::from).toList();
        Map<Severity, Long> counts = emptyCounts();
        issues.forEach(issue -> counts.merge(issue.severity(), 1L, Long::sum));

        return new AnalysisDetailResponse(
                analysis.getId(),
                analysis.getTitle(),
                analysis.getLanguage(),
                analysis.getMode(),
                analysis.getDepth(),
                analysis.getStatus(),
                analysis.getStage(),
                analysis.getSourceCode(),
                analysis.getSummary(),
                readExplanation(analysis.getExplanation()),
                issues,
                counts,
                analysis.getCorrectedCode(),
                analysis.getLlmProvider(),
                analysis.getLlmModel(),
                DemoLlmProvider.NAME.equals(analysis.getLlmProvider()),
                splitTools(analysis.getStaticTools()),
                analysis.getErrorMessage(),
                analysis.getCreatedAt(),
                analysis.getCompletedAt());
    }

    public AnalysisSummaryResponse toSummary(Analysis analysis, Map<Severity, Long> severityCounts) {
        Map<Severity, Long> counts = emptyCounts();
        if (severityCounts != null) {
            counts.putAll(severityCounts);
        }
        return new AnalysisSummaryResponse(
                analysis.getId(),
                analysis.getTitle(),
                analysis.getLanguage(),
                analysis.getMode(),
                analysis.getStatus(),
                abbreviate(analysis.getSummary()),
                analysis.getIssueCount(),
                counts,
                analysis.getCreatedAt());
    }

    public String writeExplanation(Explanation explanation) {
        try {
            return objectMapper.writeValueAsString(explanation);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize the explanation", ex);
        }
    }

    private Explanation readExplanation(String json) {
        if (json == null || json.isBlank()) {
            return Explanation.empty();
        }
        try {
            return objectMapper.readValue(json, Explanation.class);
        } catch (JsonProcessingException ex) {
            log.warn("Stored explanation could not be read: {}", ex.getOriginalMessage());
            return Explanation.empty();
        }
    }

    public static Map<Severity, Long> emptyCounts() {
        Map<Severity, Long> counts = new EnumMap<>(Severity.class);
        for (Severity severity : Severity.values()) {
            counts.put(severity, 0L);
        }
        return counts;
    }

    private static List<String> splitTools(String tools) {
        if (tools == null || tools.isBlank()) {
            return List.of();
        }
        return Arrays.stream(tools.split(",")).map(String::trim).filter(tool -> !tool.isEmpty()).toList();
    }

    private static String abbreviate(String text) {
        if (text == null || text.length() <= LIST_SUMMARY_LENGTH) {
            return text;
        }
        return text.substring(0, LIST_SUMMARY_LENGTH - 1).stripTrailing() + "…";
    }
}

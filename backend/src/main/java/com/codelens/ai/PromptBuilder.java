package com.codelens.ai;

import com.codelens.ai.LlmRequest.ReasoningEffort;
import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.staticanalysis.StaticFinding;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Turns an analysis request into the system and user prompts.
 *
 * <p>Prompt-injection defenses applied here: user code only ever appears in
 * the user message; it is fenced by markers containing a per-request random
 * token that the submitter cannot predict; and each line carries a number
 * prefix, which also lets the model cite exact lines.
 */
@Component
public class PromptBuilder {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final PromptTemplates templates;
    private final ObjectMapper objectMapper;

    public PromptBuilder(PromptTemplates templates, ObjectMapper objectMapper) {
        this.templates = templates;
        this.objectMapper = objectMapper;
    }

    public LlmRequest build(AiAnalysisRequest request) {
        String token = randomToken();
        String boundaryStart = "<<<CODELENS_SOURCE_" + token;
        String boundaryEnd = "CODELENS_SOURCE_" + token + ">>>";
        String language = request.language().displayName();
        String[] lines = request.sourceCode().split("\n", -1);

        String system = templates.render("analysis-system", Map.of(
                "language", language,
                "boundary_start", boundaryStart,
                "boundary_end", boundaryEnd,
                "mode_instructions", templates.raw("mode-" + lower(request.mode())),
                "depth_instructions", templates.raw("depth-" + lower(request.depth()))));

        String user = templates.render("analysis-user", Map.of(
                "language", language,
                "line_count", String.valueOf(lines.length),
                "static_findings", staticFindingsSection(request.staticFindings()),
                "boundary_start", boundaryStart,
                "boundary_end", boundaryEnd,
                "numbered_source", numberLines(lines)));

        Map<String, String> metadata = Map.of(
                "language", request.language().name(),
                "mode", request.mode().name(),
                "depth", request.depth().name(),
                "source", request.sourceCode());

        return new LlmRequest(system, user, AnalysisSchema.schema(), effortFor(request.depth()), metadata);
    }

    /** Appends a correction note after a reply that could not be parsed. */
    public LlmRequest repair(LlmRequest original, String reason) {
        String note = templates.render("repair", Map.of("reason", reason));
        return original.withUserPrompt(original.userPrompt() + "\n\n" + note);
    }

    static String numberLines(String[] lines) {
        int width = Math.max(3, String.valueOf(lines.length).length());
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                out.append('\n');
            }
            out.append(String.format("%" + width + "d", i + 1)).append("| ").append(lines[i]);
        }
        return out.toString();
    }

    private String staticFindingsSection(List<StaticFinding> findings) {
        if (findings == null || findings.isEmpty()) {
            return templates.raw("static-findings-none");
        }
        List<Map<String, Object>> rows = findings.stream().map(finding -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tool", finding.tool());
            row.put("rule", finding.ruleId());
            row.put("severity", finding.severity().name());
            row.put("startLine", finding.startLine());
            row.put("endLine", finding.endLine());
            row.put("message", finding.message());
            return row;
        }).toList();
        try {
            return templates.render("static-findings", Map.of(
                    "findings_json", objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(rows)));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize static findings", ex);
        }
    }

    private static ReasoningEffort effortFor(AnalysisDepth depth) {
        return switch (depth) {
            case QUICK -> ReasoningEffort.LOW;
            case STANDARD -> ReasoningEffort.MEDIUM;
            case DEEP -> ReasoningEffort.HIGH;
        };
    }

    private static String randomToken() {
        byte[] bytes = new byte[12];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }
}

package com.codelens.ai;

import com.codelens.ai.AiAnalysisResult.Component;
import com.codelens.ai.AiAnalysisResult.FlowStep;
import com.codelens.ai.AiAnalysisResult.Issue;
import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Validates and normalizes a model reply.
 *
 * <p>The model's output is untrusted: it may be malformed, incomplete, or
 * shaped by the code it was shown. Structural problems that make the reply
 * unusable (not JSON, no summary) raise {@link InvalidAiResponseException}.
 * Smaller problems are repaired conservatively: an unusable issue is dropped,
 * an unknown enum value falls back to a neutral default, and a line number
 * outside the submitted code becomes null rather than being adjusted.
 */
@org.springframework.stereotype.Component
public class AiResponseParser {

    private static final Logger log = LoggerFactory.getLogger(AiResponseParser.class);

    private static final int MAX_TITLE = 300;
    private static final int MAX_TEXT = 4_000;
    private static final int MAX_CODE = 60_000;
    private static final int MAX_ITEMS = 60;
    private static final double DEFAULT_CONFIDENCE = 0.5;

    private static final Map<String, IssueCategory> CATEGORY_ALIASES = Map.ofEntries(
            Map.entry("VULNERABILITY", IssueCategory.SECURITY),
            Map.entry("SECURITY_VULNERABILITY", IssueCategory.SECURITY),
            Map.entry("RESOURCE", IssueCategory.RESOURCE_MANAGEMENT),
            Map.entry("RESOURCE_LEAK", IssueCategory.RESOURCE_MANAGEMENT),
            Map.entry("MEMORY", IssueCategory.RESOURCE_MANAGEMENT),
            Map.entry("CONCURRENCY", IssueCategory.ASYNC),
            Map.entry("ASYNCHRONOUS", IssueCategory.ASYNC),
            Map.entry("TYPE", IssueCategory.TYPE_SAFETY),
            Map.entry("TYPES", IssueCategory.TYPE_SAFETY),
            Map.entry("STYLE", IssueCategory.CODE_QUALITY),
            Map.entry("MAINTAINABILITY", IssueCategory.CODE_QUALITY),
            Map.entry("QUALITY", IssueCategory.CODE_QUALITY),
            Map.entry("ERROR", IssueCategory.BUG),
            Map.entry("CORRECTNESS", IssueCategory.BUG));

    private static final Map<String, Severity> SEVERITY_ALIASES = Map.of(
            "BLOCKER", Severity.CRITICAL,
            "SEVERE", Severity.HIGH,
            "MAJOR", Severity.HIGH,
            "ERROR", Severity.HIGH,
            "MODERATE", Severity.MEDIUM,
            "WARNING", Severity.MEDIUM,
            "MINOR", Severity.LOW,
            "INFORMATIONAL", Severity.INFO,
            "NOTE", Severity.INFO);

    private final ObjectMapper objectMapper;

    public AiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * @param sourceLineCount number of lines in the submitted code; line numbers
     *                        outside {@code 1..sourceLineCount} are discarded
     */
    public AiAnalysisResult parse(String rawResponse, int sourceLineCount) {
        JsonNode root = readObject(rawResponse);

        String summary = text(root, "summary", MAX_TEXT);
        if (summary == null) {
            throw new InvalidAiResponseException("the required field \"summary\" is missing or empty");
        }
        requireArrayIfPresent(root, "issues");
        requireArrayIfPresent(root, "executionFlow");
        requireArrayIfPresent(root, "components");

        return new AiAnalysisResult(
                summary,
                text(root, "purpose", MAX_TEXT),
                parseFlow(root.get("executionFlow")),
                parseComponents(root.get("components")),
                parseIssues(root.get("issues"), sourceLineCount),
                parseStrings(root.get("overallRecommendations")),
                code(root, "correctedSource"));
    }

    private JsonNode readObject(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            throw new InvalidAiResponseException("the reply was empty");
        }
        String json = extractJsonObject(rawResponse);
        try {
            JsonNode node = objectMapper.readTree(json);
            if (node == null || !node.isObject()) {
                throw new InvalidAiResponseException("the reply was not a JSON object");
            }
            return node;
        } catch (JsonProcessingException ex) {
            throw new InvalidAiResponseException(
                    "the reply was not valid JSON (" + ex.getOriginalMessage() + ")", ex);
        }
    }

    /**
     * Tolerates a Markdown fence or stray prose around the object by taking the
     * text from the first '{' to the last '}'.
     */
    static String extractJsonObject(String raw) {
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new InvalidAiResponseException("the reply did not contain a JSON object");
        }
        return raw.substring(start, end + 1);
    }

    private List<Issue> parseIssues(JsonNode node, int sourceLineCount) {
        List<Issue> issues = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return issues;
        }
        for (JsonNode item : node) {
            if (issues.size() >= MAX_ITEMS) {
                break;
            }
            if (!item.isObject()) {
                continue;
            }
            String title = text(item, "title", MAX_TITLE);
            String description = text(item, "description", MAX_TEXT);
            if (title == null || description == null) {
                log.debug("Dropping AI issue without a title or description");
                continue;
            }
            Integer[] lines = parseLines(item, sourceLineCount);
            issues.add(new Issue(
                    title,
                    parseCategory(item.get("category")),
                    parseSeverity(item.get("severity")),
                    parseConfidence(item.get("confidence")),
                    lines[0],
                    lines[1],
                    description,
                    text(item, "rootCause", MAX_TEXT),
                    text(item, "impact", MAX_TEXT),
                    text(item, "suggestedFix", MAX_TEXT),
                    code(item, "correctedCode")));
        }
        return issues;
    }

    /**
     * Returns {start, end}, or {null, null} when the location is missing or
     * does not fall inside the submitted code. A location is never guessed.
     */
    private static Integer[] parseLines(JsonNode item, int sourceLineCount) {
        Integer start = wholeNumber(item.get("startLine"));
        Integer end = wholeNumber(item.get("endLine"));
        if (start == null && end != null) {
            start = end;
        }
        if (end == null && start != null) {
            end = start;
        }
        if (start == null || start < 1 || end < start || end > sourceLineCount) {
            return new Integer[] {null, null};
        }
        return new Integer[] {start, end};
    }

    private static Integer wholeNumber(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isIntegralNumber() && node.canConvertToInt()) {
            return node.intValue();
        }
        if (node.isTextual()) {
            try {
                return Integer.valueOf(node.textValue().trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static IssueCategory parseCategory(JsonNode node) {
        String key = enumKey(node);
        if (key == null) {
            return IssueCategory.BUG;
        }
        try {
            return IssueCategory.valueOf(key);
        } catch (IllegalArgumentException ex) {
            return CATEGORY_ALIASES.getOrDefault(key, IssueCategory.BUG);
        }
    }

    private static Severity parseSeverity(JsonNode node) {
        String key = enumKey(node);
        if (key == null) {
            return Severity.MEDIUM;
        }
        try {
            return Severity.valueOf(key);
        } catch (IllegalArgumentException ex) {
            return SEVERITY_ALIASES.getOrDefault(key, Severity.MEDIUM);
        }
    }

    private static String enumKey(JsonNode node) {
        if (node == null || !node.isTextual() || node.textValue().isBlank()) {
            return null;
        }
        return node.textValue().trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
    }

    private static double parseConfidence(JsonNode node) {
        double value;
        if (node != null && node.isNumber()) {
            value = node.doubleValue();
        } else if (node != null && node.isTextual()) {
            try {
                value = Double.parseDouble(node.textValue().trim().replace("%", ""));
            } catch (NumberFormatException ex) {
                return DEFAULT_CONFIDENCE;
            }
        } else {
            return DEFAULT_CONFIDENCE;
        }
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return DEFAULT_CONFIDENCE;
        }
        // Some models answer on a 0-100 scale despite the instructions.
        if (value > 1 && value <= 100) {
            value = value / 100;
        }
        return Math.max(0, Math.min(1, value));
    }

    private static List<FlowStep> parseFlow(JsonNode node) {
        List<FlowStep> steps = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return steps;
        }
        for (JsonNode item : node) {
            if (steps.size() >= MAX_ITEMS) {
                break;
            }
            String description = item.isTextual()
                    ? clean(item.textValue(), MAX_TEXT)
                    : text(item, "description", MAX_TEXT);
            if (description != null) {
                // Renumber so the sequence is always 1..n regardless of what was sent.
                steps.add(new FlowStep(steps.size() + 1, description));
            }
        }
        return steps;
    }

    private static List<Component> parseComponents(JsonNode node) {
        List<Component> components = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return components;
        }
        for (JsonNode item : node) {
            if (components.size() >= MAX_ITEMS) {
                break;
            }
            String name = text(item, "name", MAX_TITLE);
            String description = text(item, "description", MAX_TEXT);
            if (name != null && description != null) {
                components.add(new Component(name, description));
            }
        }
        return components;
    }

    private static List<String> parseStrings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node == null || !node.isArray()) {
            return values;
        }
        for (JsonNode item : node) {
            if (values.size() >= MAX_ITEMS) {
                break;
            }
            String value = item.isTextual() ? clean(item.textValue(), MAX_TEXT) : null;
            if (value != null) {
                values.add(value);
            }
        }
        return values;
    }

    private static void requireArrayIfPresent(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node != null && !node.isNull() && !node.isArray()) {
            throw new InvalidAiResponseException("the field \"" + field + "\" must be an array");
        }
    }

    private static String text(JsonNode parent, String field, int maxLength) {
        JsonNode node = parent == null ? null : parent.get(field);
        if (node == null || !node.isTextual()) {
            return null;
        }
        return clean(node.textValue(), maxLength);
    }

    /** Code keeps its internal whitespace; only surrounding blank lines and fences are removed. */
    private static String code(JsonNode parent, String field) {
        JsonNode node = parent == null ? null : parent.get(field);
        if (node == null || !node.isTextual() || node.textValue().isBlank()) {
            return null;
        }
        String value = stripCodeFence(node.textValue().replace("\r\n", "\n")).stripTrailing();
        value = value.replaceFirst("^(\\s*\\n)+", "");
        if (value.isBlank()) {
            return null;
        }
        return value.length() > MAX_CODE ? value.substring(0, MAX_CODE) : value;
    }

    private static String stripCodeFence(String value) {
        String trimmed = value.strip();
        if (trimmed.startsWith("```") && trimmed.endsWith("```") && trimmed.length() > 6) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                return trimmed.substring(firstNewline + 1, trimmed.length() - 3);
            }
        }
        return value;
    }

    private static String clean(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength - 1) + "…" : trimmed;
    }
}

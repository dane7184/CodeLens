package com.codelens.ai;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Severity;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON Schema for the model reply. It stays within the subset accepted by
 * schema-constrained output modes: every property is required, objects are
 * closed, and optional values are expressed as nullable.
 */
public final class AnalysisSchema {

    private static final Map<String, Object> SCHEMA = build();

    private AnalysisSchema() {
    }

    public static Map<String, Object> schema() {
        return SCHEMA;
    }

    private static Map<String, Object> build() {
        Map<String, Object> flowStep = object(ordered(
                "step", Map.of("type", "integer"),
                "description", Map.of("type", "string")));

        Map<String, Object> component = object(ordered(
                "name", Map.of("type", "string"),
                "description", Map.of("type", "string")));

        Map<String, Object> issue = object(ordered(
                "title", Map.of("type", "string"),
                "category", enumOf(IssueCategory.values()),
                "severity", enumOf(Severity.values()),
                "confidence", Map.of("type", "number"),
                "startLine", nullable("integer"),
                "endLine", nullable("integer"),
                "description", Map.of("type", "string"),
                "rootCause", Map.of("type", "string"),
                "impact", Map.of("type", "string"),
                "suggestedFix", Map.of("type", "string"),
                "correctedCode", nullable("string")));

        return object(ordered(
                "summary", Map.of("type", "string"),
                "purpose", Map.of("type", "string"),
                "executionFlow", arrayOf(flowStep),
                "components", arrayOf(component),
                "issues", arrayOf(issue),
                "overallRecommendations", arrayOf(Map.of("type", "string")),
                "correctedSource", nullable("string")));
    }

    private static Map<String, Object> object(Map<String, Object> properties) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", List.copyOf(properties.keySet()));
        schema.put("additionalProperties", false);
        return schema;
    }

    private static Map<String, Object> arrayOf(Map<String, Object> items) {
        return Map.of("type", "array", "items", items);
    }

    private static Map<String, Object> nullable(String type) {
        return Map.of("anyOf", List.of(Map.of("type", type), Map.of("type", "null")));
    }

    private static Map<String, Object> enumOf(Enum<?>[] values) {
        return Map.of("type", "string", "enum", Arrays.stream(values).map(Enum::name).toList());
    }

    private static Map<String, Object> ordered(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return map;
    }
}

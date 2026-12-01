package com.codelens.ai;

import java.util.Map;

/**
 * A provider-neutral completion request.
 *
 * @param systemPrompt instructions; never contains user-submitted text
 * @param userPrompt   the material to analyze
 * @param jsonSchema   JSON Schema the reply must satisfy; providers that support
 *                     schema-constrained output enforce it
 * @param effort       how much reasoning to spend, for providers that expose it
 * @param metadata     structured context (language, mode, source) for the offline
 *                     provider and for logging; remote providers ignore it
 */
public record LlmRequest(
        String systemPrompt,
        String userPrompt,
        Map<String, Object> jsonSchema,
        ReasoningEffort effort,
        Map<String, String> metadata) {

    public enum ReasoningEffort {
        LOW,
        MEDIUM,
        HIGH
    }

    public LlmRequest withUserPrompt(String newUserPrompt) {
        return new LlmRequest(systemPrompt, newUserPrompt, jsonSchema, effort, metadata);
    }
}

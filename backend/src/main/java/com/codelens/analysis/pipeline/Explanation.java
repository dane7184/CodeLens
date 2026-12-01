package com.codelens.analysis.pipeline;

import java.util.List;

/** The structured explanation stored with an analysis (serialized as JSON). */
public record Explanation(
        String purpose,
        List<FlowStep> executionFlow,
        List<Component> components,
        List<String> recommendations,
        List<String> warnings) {

    public record FlowStep(int step, String description) {
    }

    public record Component(String name, String description) {
    }

    public static Explanation empty() {
        return new Explanation(null, List.of(), List.of(), List.of(), List.of());
    }
}

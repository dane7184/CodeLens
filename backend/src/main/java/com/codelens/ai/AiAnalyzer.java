package com.codelens.ai;

import com.codelens.analysis.pipeline.SourceValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Runs one AI analysis: builds the prompt, calls the configured provider, and
 * validates the reply. A reply that cannot be parsed is retried once with a
 * note describing what was wrong.
 */
@Service
public class AiAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(AiAnalyzer.class);

    private final LlmProvider provider;
    private final PromptBuilder promptBuilder;
    private final AiResponseParser parser;

    public AiAnalyzer(LlmProvider provider, PromptBuilder promptBuilder, AiResponseParser parser) {
        this.provider = provider;
        this.promptBuilder = promptBuilder;
        this.parser = parser;
    }

    /** The validated analysis together with the model that produced it. */
    public record Outcome(AiAnalysisResult result, String provider, String model) {
    }

    public LlmProvider provider() {
        return provider;
    }

    /**
     * @throws LlmException when the provider fails or its reply stays unusable
     */
    public Outcome analyze(AiAnalysisRequest request) {
        int lineCount = SourceValidator.countLines(request.sourceCode());
        LlmRequest llmRequest = promptBuilder.build(request);

        LlmResponse response = provider.complete(llmRequest);
        try {
            return outcome(response, lineCount);
        } catch (InvalidAiResponseException first) {
            log.warn("AI reply from {} could not be parsed ({}); asking again", provider.name(), first.getMessage());
            LlmResponse retry = provider.complete(promptBuilder.repair(llmRequest, first.getMessage()));
            try {
                return outcome(retry, lineCount);
            } catch (InvalidAiResponseException second) {
                throw new LlmException(LlmException.Kind.INVALID_RESPONSE,
                        "AI reply was invalid twice: " + second.getMessage(), second);
            }
        }
    }

    private Outcome outcome(LlmResponse response, int lineCount) {
        AiAnalysisResult result = parser.parse(response.text(), lineCount);
        String model = response.model() != null ? response.model() : provider.model();
        return new Outcome(result, provider.name(), model);
    }
}

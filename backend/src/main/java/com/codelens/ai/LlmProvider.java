package com.codelens.ai;

/**
 * The only thing the analysis code knows about a language model. Implementations
 * own transport concerns: authentication, timeouts, retries and error mapping.
 */
public interface LlmProvider {

    /** Short identifier stored with each analysis, for example {@code anthropic}. */
    String name();

    /** The model this provider is configured to call. */
    String model();

    /**
     * True for the built-in offline provider, whose output comes from pattern
     * rules rather than a language model. The UI labels its results.
     */
    default boolean isDemo() {
        return false;
    }

    /**
     * Sends one request and returns the complete text of the reply.
     *
     * @throws LlmException when the provider cannot produce a complete reply
     */
    LlmResponse complete(LlmRequest request);
}

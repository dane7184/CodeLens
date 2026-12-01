package com.codelens.ai;

/**
 * @param text  the complete reply text
 * @param model the model that actually produced it (may differ from the
 *              requested one when a provider-side fallback ran)
 */
public record LlmResponse(String text, String model) {
}

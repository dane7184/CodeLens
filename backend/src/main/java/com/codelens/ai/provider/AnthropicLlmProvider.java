package com.codelens.ai.provider;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.NotFoundException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.errors.UnprocessableEntityException;
import com.anthropic.helpers.BetaMessageAccumulator;
import com.anthropic.models.beta.messages.BetaFallbacksParam;
import com.anthropic.models.beta.messages.BetaJsonOutputFormat;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaRawMessageStreamEvent;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.codelens.ai.LlmException;
import com.codelens.ai.LlmException.Kind;
import com.codelens.ai.LlmProvider;
import com.codelens.ai.LlmRequest;
import com.codelens.ai.LlmRequest.ReasoningEffort;
import com.codelens.ai.LlmResponse;
import com.codelens.common.config.CodeLensProperties;
import java.io.InterruptedIOException;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Claude through the official Anthropic Java SDK.
 *
 * <p>Notes on how the request is built:
 * <ul>
 *   <li>The reply is constrained to the analysis JSON schema with structured
 *       outputs, so it always parses.</li>
 *   <li>Reasoning depth is controlled with {@code effort}. Current Claude
 *       models reject sampling parameters, so {@code LLM_TEMPERATURE} is not
 *       sent to this provider.</li>
 *   <li>The request streams and is accumulated, which avoids HTTP timeouts on
 *       long replies.</li>
 *   <li>Server-side refusal fallbacks are enabled by default: if the primary
 *       model declines on policy grounds (possible when reviewing vulnerable
 *       code), the API reruns the request on a fallback model in the same
 *       call. Disable with {@code LLM_REFUSAL_FALLBACK=false}.</li>
 * </ul>
 */
public class AnthropicLlmProvider implements LlmProvider {

    public static final String NAME = "anthropic";
    public static final String DEFAULT_MODEL = "claude-opus-5-5";
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

    private final AnthropicClient client;
    private final CodeLensProperties.Llm settings;
    private final String model;

    public AnthropicLlmProvider(CodeLensProperties.Llm settings) {
        if (settings.apiKey() == null || settings.apiKey().isBlank()) {
            throw new IllegalStateException("LLM_API_KEY is required when LLM_PROVIDER=anthropic");
        }
        this.settings = settings;
        this.model = settings.model() == null || settings.model().isBlank() ? DEFAULT_MODEL : settings.model();

        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder()
                .apiKey(settings.apiKey())
                .timeout(settings.timeout())
                .maxRetries(settings.maxRetries());
        if (settings.baseUrl() != null && !settings.baseUrl().isBlank()) {
            builder.baseUrl(settings.baseUrl());
        }
        this.client = builder.build();
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(settings.maxTokens())
                .system(request.systemPrompt())
                .addUserMessage(request.userPrompt())
                .outputConfig(BetaOutputConfig.builder()
                        .effort(effort(request.effort()))
                        .format(BetaJsonOutputFormat.builder().schema(schema(request.jsonSchema())).build())
                        .build());
        if (settings.refusalFallback()) {
            params.addBeta(FALLBACK_BETA).fallbacks(BetaFallbacksParam.ofDefault());
        }

        BetaMessage message = send(params.build());

        BetaStopReason stopReason = message.stopReason().orElse(null);
        if (BetaStopReason.REFUSAL.equals(stopReason)) {
            String category = message.stopDetails()
                    .map(details -> String.valueOf(details.category()))
                    .orElse("unspecified");
            throw new LlmException(Kind.REFUSED, "Claude declined the request (category: " + category + ")");
        }
        if (BetaStopReason.MAX_TOKENS.equals(stopReason)
                || BetaStopReason.MODEL_CONTEXT_WINDOW_EXCEEDED.equals(stopReason)) {
            throw new LlmException(Kind.INCOMPLETE, "Claude stopped at the token limit before finishing the reply");
        }

        String text = message.content().stream()
                .flatMap(block -> block.text().stream())
                .map(block -> block.text())
                .collect(Collectors.joining());
        if (text.isBlank()) {
            throw new LlmException(Kind.INVALID_RESPONSE, "Claude returned no text content");
        }
        // With a fallback the reply names the model that actually answered.
        return new LlmResponse(text, message.model().asString());
    }

    private BetaMessage send(MessageCreateParams params) {
        BetaMessageAccumulator accumulator = BetaMessageAccumulator.create();
        try (StreamResponse<BetaRawMessageStreamEvent> stream = client.beta().messages().createStreaming(params)) {
            stream.stream().forEach(accumulator::accumulate);
            return accumulator.message();
        } catch (UnauthorizedException | PermissionDeniedException ex) {
            throw new LlmException(Kind.CONFIGURATION, "Anthropic rejected the API key or its permissions", ex);
        } catch (NotFoundException ex) {
            throw new LlmException(Kind.CONFIGURATION, "Anthropic does not recognize the model '" + model + "'", ex);
        } catch (RateLimitException ex) {
            throw new LlmException(Kind.RATE_LIMITED, "Anthropic rate limit reached", ex);
        } catch (BadRequestException | UnprocessableEntityException ex) {
            throw new LlmException(Kind.REJECTED, "Anthropic rejected the request (HTTP " + ex.statusCode() + ")", ex);
        } catch (AnthropicServiceException ex) {
            Kind kind = ex.statusCode() >= 500 ? Kind.UNAVAILABLE : Kind.REJECTED;
            throw new LlmException(kind, "Anthropic returned HTTP " + ex.statusCode(), ex);
        } catch (AnthropicIoException ex) {
            Kind kind = ex.getCause() instanceof InterruptedIOException ? Kind.TIMEOUT : Kind.UNAVAILABLE;
            throw new LlmException(kind, "Could not complete the request to Anthropic", ex);
        } catch (AnthropicException ex) {
            throw new LlmException(Kind.UNAVAILABLE, "The Anthropic request failed", ex);
        } catch (IllegalStateException ex) {
            // The accumulator has no message when the stream ended before it began.
            throw new LlmException(Kind.INVALID_RESPONSE, "The Anthropic stream ended without a message", ex);
        }
    }

    private static BetaJsonOutputFormat.Schema schema(Map<String, Object> jsonSchema) {
        BetaJsonOutputFormat.Schema.Builder builder = BetaJsonOutputFormat.Schema.builder();
        jsonSchema.forEach((key, value) -> builder.putAdditionalProperty(key, JsonValue.from(value)));
        return builder.build();
    }

    private static BetaOutputConfig.Effort effort(ReasoningEffort effort) {
        return switch (effort) {
            case LOW -> BetaOutputConfig.Effort.LOW;
            case MEDIUM -> BetaOutputConfig.Effort.MEDIUM;
            case HIGH -> BetaOutputConfig.Effort.HIGH;
        };
    }
}

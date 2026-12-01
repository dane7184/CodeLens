package com.codelens.ai.provider;

import com.codelens.ai.LlmException;
import com.codelens.ai.LlmException.Kind;
import com.codelens.ai.LlmProvider;
import com.codelens.ai.LlmRequest;
import com.codelens.ai.LlmResponse;
import com.codelens.common.config.CodeLensProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Provider for services that implement the OpenAI chat-completions protocol
 * (hosted APIs, gateways, or local servers such as Ollama and vLLM). It is
 * selected with {@code LLM_PROVIDER=openai-compatible} and needs
 * {@code LLM_BASE_URL} and {@code LLM_MODEL}.
 */
public class OpenAiCompatibleLlmProvider implements LlmProvider {

    public static final String NAME = "openai-compatible";
    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleLlmProvider.class);

    private final RestClient restClient;
    private final CodeLensProperties.Llm settings;

    public OpenAiCompatibleLlmProvider(CodeLensProperties.Llm settings) {
        this(settings, defaultClient(settings));
    }

    OpenAiCompatibleLlmProvider(CodeLensProperties.Llm settings, RestClient restClient) {
        if (isBlank(settings.baseUrl()) || isBlank(settings.model())) {
            throw new IllegalStateException(
                    "LLM_BASE_URL and LLM_MODEL are required when LLM_PROVIDER=openai-compatible");
        }
        this.settings = settings;
        this.restClient = restClient;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String model() {
        return settings.model();
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", settings.model());
        body.put("temperature", settings.temperature());
        body.put("max_tokens", settings.maxTokens());
        body.put("response_format", Map.of("type", "json_object"));
        body.put("messages", List.of(
                Map.of("role", "system", "content", request.systemPrompt()),
                Map.of("role", "user", "content", request.userPrompt())));

        LlmException lastFailure = null;
        for (int attempt = 0; attempt <= settings.maxRetries(); attempt++) {
            if (attempt > 0) {
                pause(attempt);
            }
            try {
                return read(send(body));
            } catch (LlmException ex) {
                if (!isRetryable(ex.kind())) {
                    throw ex;
                }
                lastFailure = ex;
                log.warn("LLM request failed ({}), attempt {} of {}", ex.kind(), attempt + 1, settings.maxRetries() + 1);
            }
        }
        throw lastFailure;
    }

    private JsonNode send(Map<String, Object> body) {
        try {
            return restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            // The response body can echo the request, so only the status is kept.
            String message = "LLM endpoint returned HTTP " + status;
            if (status == 401 || status == 403) {
                throw new LlmException(Kind.CONFIGURATION, message, ex);
            }
            if (status == 429) {
                throw new LlmException(Kind.RATE_LIMITED, message, ex);
            }
            if (status == 408 || status >= 500) {
                throw new LlmException(Kind.UNAVAILABLE, message, ex);
            }
            throw new LlmException(Kind.REJECTED, message, ex);
        } catch (ResourceAccessException ex) {
            if (ex.getCause() instanceof HttpTimeoutException) {
                throw new LlmException(Kind.TIMEOUT, "LLM request timed out", ex);
            }
            throw new LlmException(Kind.UNAVAILABLE, "Could not reach the LLM endpoint", ex);
        }
    }

    private LlmResponse read(JsonNode response) {
        JsonNode choice = response == null ? null : response.path("choices").path(0);
        if (choice == null || choice.isMissingNode()) {
            throw new LlmException(Kind.INVALID_RESPONSE, "LLM response did not contain a choice");
        }
        String finishReason = choice.path("finish_reason").asText("");
        if ("length".equals(finishReason)) {
            throw new LlmException(Kind.INCOMPLETE, "LLM response was cut off at the token limit");
        }
        if ("content_filter".equals(finishReason)) {
            throw new LlmException(Kind.REFUSED, "LLM response was blocked by the provider's content filter");
        }
        JsonNode message = choice.path("message");
        if (message.hasNonNull("refusal")) {
            throw new LlmException(Kind.REFUSED, "The model declined the request");
        }
        String content = message.path("content").asText("");
        if (content.isBlank()) {
            throw new LlmException(Kind.INVALID_RESPONSE, "LLM response was empty");
        }
        return new LlmResponse(content, response.path("model").asText(settings.model()));
    }

    private void pause(int attempt) {
        try {
            Thread.sleep(settings.retryBackoff().toMillis() * (1L << (attempt - 1)));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new LlmException(Kind.UNAVAILABLE, "Interrupted while waiting to retry", ex);
        }
    }

    private static boolean isRetryable(Kind kind) {
        return kind == Kind.RATE_LIMITED || kind == Kind.UNAVAILABLE || kind == Kind.TIMEOUT;
    }

    private static RestClient defaultClient(CodeLensProperties.Llm settings) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(settings.connectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        Duration timeout = settings.timeout();
        factory.setReadTimeout(timeout);
        // Buffering sends a Content-Length instead of a chunked body, which some
        // gateways and local model servers do not accept.
        RestClient.Builder builder = RestClient.builder()
                .requestFactory(new BufferingClientHttpRequestFactory(factory))
                .baseUrl(stripTrailingSlash(settings.baseUrl()));
        if (!isBlank(settings.apiKey())) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + settings.apiKey());
        }
        return builder.build();
    }

    private static String stripTrailingSlash(String url) {
        return url == null ? null : url.replaceAll("/+$", "");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

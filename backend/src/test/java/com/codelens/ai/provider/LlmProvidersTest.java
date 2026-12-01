package com.codelens.ai.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.codelens.ai.AiAnalysisResult;
import com.codelens.ai.AiResponseParser;
import com.codelens.ai.AnalysisSchema;
import com.codelens.ai.LlmException;
import com.codelens.ai.LlmException.Kind;
import com.codelens.ai.LlmRequest;
import com.codelens.ai.LlmRequest.ReasoningEffort;
import com.codelens.ai.LlmResponse;
import com.codelens.analysis.model.Severity;
import com.codelens.common.config.CodeLensProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Provider behavior against canned HTTP responses. Nothing here calls a real model API. */
class LlmProvidersTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static LlmRequest request(String language, String mode, String source) {
        return new LlmRequest("system prompt", "user prompt", AnalysisSchema.schema(), ReasoningEffort.MEDIUM,
                Map.of("language", language, "mode", mode, "source", source));
    }

    private static CodeLensProperties.Llm settings(String provider, String apiKey, String baseUrl, String model) {
        return new CodeLensProperties.Llm(provider, apiKey, baseUrl, model, 0.1, 4_000, Duration.ofSeconds(5),
                Duration.ofSeconds(2), 2, Duration.ofMillis(1), true);
    }

    @Nested
    class Demo {

        private final DemoLlmProvider provider = new DemoLlmProvider(MAPPER);
        private final AiResponseParser parser = new AiResponseParser(MAPPER);

        @Test
        void producesAReplyTheParserAccepts() {
            String source = "public class A {\n    boolean admin(String role) {\n        return role == \"admin\";\n    }\n}";

            LlmResponse response = provider.complete(request("JAVA", "FULL", source));
            AiAnalysisResult result = parser.parse(response.text(), 5);

            assertThat(provider.isDemo()).isTrue();
            assertThat(result.summary()).contains("not a language model");
            assertThat(result.components()).extracting(AiAnalysisResult.Component::name).contains("A");
            assertThat(result.issues()).singleElement().satisfies(issue -> {
                assertThat(issue.startLine()).isEqualTo(3);
                assertThat(issue.severity()).isEqualTo(Severity.HIGH);
            });
        }

        @Test
        void reportsNothingInExplainModeOrForCleanCode() {
            String risky = "def add(item, bucket=[]):\n    return bucket\n";

            assertThat(parser.parse(provider.complete(request("PYTHON", "EXPLAIN", risky)).text(), 2).issues())
                    .isEmpty();
            assertThat(parser.parse(provider.complete(request("PYTHON", "FULL", "def ok():\n    return 1\n")).text(), 2)
                    .issues()).isEmpty();
        }

        @Test
        void ignoresPatternsInsideComments() {
            String source = "// if (role == \"admin\") was the old check\nclass A {}";

            assertThat(parser.parse(provider.complete(request("JAVA", "FULL", source)).text(), 2).issues()).isEmpty();
        }

        @Test
        void requiresTheStructuredMetadata() {
            LlmRequest withoutMetadata = new LlmRequest("s", "u", Map.of(), ReasoningEffort.LOW, Map.of());

            assertThatThrownBy(() -> provider.complete(withoutMetadata)).isInstanceOf(LlmException.class);
        }
    }

    @Nested
    class OpenAiCompatible {

        private MockRestServiceServer server;
        private OpenAiCompatibleLlmProvider provider;

        @BeforeEach
        void setUp() {
            RestClient.Builder builder = RestClient.builder().baseUrl("https://llm.test/v1");
            server = MockRestServiceServer.bindTo(builder).build();
            provider = new OpenAiCompatibleLlmProvider(
                    settings("openai-compatible", "key", "https://llm.test/v1", "test-model"), builder.build());
        }

        @Test
        void sendsBothPromptsAndReturnsTheContent() {
            server.expect(requestTo("https://llm.test/v1/chat/completions"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(jsonPath("$.model").value("test-model"))
                    .andExpect(jsonPath("$.temperature").value(0.1))
                    .andExpect(jsonPath("$.max_tokens").value(4000))
                    .andExpect(jsonPath("$.response_format.type").value("json_object"))
                    .andExpect(jsonPath("$.messages[0].role").value("system"))
                    .andExpect(jsonPath("$.messages[0].content").value("system prompt"))
                    .andExpect(jsonPath("$.messages[1].content").value("user prompt"))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andRespond(withSuccess("""
                            {"model": "served-model", "choices": [
                              {"finish_reason": "stop", "message": {"role": "assistant", "content": "{\\"summary\\": \\"ok\\"}"}}
                            ]}""", MediaType.APPLICATION_JSON));

            LlmResponse response = provider.complete(request("JAVA", "FULL", "class A {}"));

            assertThat(response.text()).isEqualTo("{\"summary\": \"ok\"}");
            assertThat(response.model()).isEqualTo("served-model");
            server.verify();
        }

        @Test
        void retriesTransientFailuresThenSucceeds() {
            server.expect(ExpectedCount.once(), requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
            server.expect(ExpectedCount.once(), requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
            server.expect(ExpectedCount.once(), requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withSuccess(
                            "{\"choices\": [{\"finish_reason\": \"stop\", \"message\": {\"content\": \"{}\"}}]}",
                            MediaType.APPLICATION_JSON));

            assertThat(provider.complete(request("JAVA", "FULL", "x")).text()).isEqualTo("{}");
            server.verify();
        }

        @Test
        void givesUpAfterTheConfiguredRetries() {
            server.expect(ExpectedCount.times(3), requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withStatus(HttpStatus.BAD_GATEWAY));

            assertThatThrownBy(() -> provider.complete(request("JAVA", "FULL", "x")))
                    .isInstanceOfSatisfying(LlmException.class, ex -> assertThat(ex.kind()).isEqualTo(Kind.UNAVAILABLE));
            server.verify();
        }

        @Test
        void doesNotRetryAuthenticationOrRequestErrors() {
            server.expect(ExpectedCount.once(), requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("{\"error\": \"bad key sk-secret\"}"));

            assertThatThrownBy(() -> provider.complete(request("JAVA", "FULL", "x")))
                    .isInstanceOfSatisfying(LlmException.class, ex -> {
                        assertThat(ex.kind()).isEqualTo(Kind.CONFIGURATION);
                        // Neither message carries anything from the provider's response body.
                        assertThat(ex.getMessage()).doesNotContain("sk-secret");
                        assertThat(ex.userMessage()).doesNotContain("sk-secret");
                    });
            server.verify();
        }

        @Test
        void reportsTruncatedRepliesAsIncomplete() {
            server.expect(requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withSuccess(
                            "{\"choices\": [{\"finish_reason\": \"length\", \"message\": {\"content\": \"{\\\"summ\"}}]}",
                            MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> provider.complete(request("JAVA", "FULL", "x")))
                    .isInstanceOfSatisfying(LlmException.class, ex -> assertThat(ex.kind()).isEqualTo(Kind.INCOMPLETE));
        }

        @Test
        void reportsRefusalsAndEmptyReplies() {
            server.expect(requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withSuccess(
                            "{\"choices\": [{\"finish_reason\": \"content_filter\", \"message\": {\"content\": \"\"}}]}",
                            MediaType.APPLICATION_JSON));
            assertThatThrownBy(() -> provider.complete(request("JAVA", "FULL", "x")))
                    .isInstanceOfSatisfying(LlmException.class, ex -> assertThat(ex.kind()).isEqualTo(Kind.REFUSED));

            server.reset();
            server.expect(requestTo("https://llm.test/v1/chat/completions"))
                    .andRespond(withSuccess("{\"choices\": []}", MediaType.APPLICATION_JSON));
            assertThatThrownBy(() -> provider.complete(request("JAVA", "FULL", "x")))
                    .isInstanceOfSatisfying(LlmException.class,
                            ex -> assertThat(ex.kind()).isEqualTo(Kind.INVALID_RESPONSE));
        }
    }

    @Nested
    class Configuration {

        private final LlmProviderConfig config = new LlmProviderConfig();

        @Test
        void defaultsToTheDemoProvider() {
            assertThat(config.llmProvider(properties(settings("", "", "", "")), MAPPER).isDemo()).isTrue();
            assertThat(config.llmProvider(properties(settings("demo", "", "", "")), MAPPER).name()).isEqualTo("demo");
        }

        @Test
        void buildsTheAnthropicProviderWithTheDefaultModel() {
            var provider = config.llmProvider(properties(settings("anthropic", "test-key", "", "")), MAPPER);

            assertThat(provider.name()).isEqualTo("anthropic");
            assertThat(provider.model()).isEqualTo("claude-opus-5-5");
            assertThat(provider.isDemo()).isFalse();
        }

        @Test
        void failsFastOnMissingOrUnknownSettings() {
            assertThatThrownBy(() -> config.llmProvider(properties(settings("anthropic", "", "", "")), MAPPER))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("LLM_API_KEY");
            assertThatThrownBy(() -> config.llmProvider(properties(settings("openai-compatible", "k", "", "")), MAPPER))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("LLM_BASE_URL");
            assertThatThrownBy(() -> config.llmProvider(properties(settings("mystery", "k", "", "")), MAPPER))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("Unknown LLM_PROVIDER");
        }

        private static CodeLensProperties properties(CodeLensProperties.Llm llm) {
            return new CodeLensProperties(null, null, llm, null, null);
        }
    }
}

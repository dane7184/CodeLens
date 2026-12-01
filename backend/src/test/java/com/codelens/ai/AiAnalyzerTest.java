package com.codelens.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.staticanalysis.StaticFinding;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Uses a mocked provider throughout: no test here talks to a real model. */
class AiAnalyzerTest {

    private static final String SOURCE = "int a = 1;\nint b = a / 0;\nreturn b;";
    private static final String VALID_REPLY = """
            {"summary": "Divides by zero.", "issues": [
              {"title": "Division by zero", "category": "BUG", "severity": "HIGH", "confidence": 0.9,
               "startLine": 2, "endLine": 2, "description": "The divisor is zero."}
            ]}
            """;

    private LlmProvider provider;
    private AiAnalyzer analyzer;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        provider = mock(LlmProvider.class);
        when(provider.name()).thenReturn("mock");
        when(provider.model()).thenReturn("mock-model");
        analyzer = new AiAnalyzer(
                provider, new PromptBuilder(new PromptTemplates(), objectMapper), new AiResponseParser(objectMapper));
    }

    @Test
    void returnsTheValidatedResultWithProviderAndModel() {
        when(provider.complete(any())).thenReturn(new LlmResponse(VALID_REPLY, "served-model"));

        AiAnalyzer.Outcome outcome = analyzer.analyze(request(List.of()));

        assertThat(outcome.provider()).isEqualTo("mock");
        assertThat(outcome.model()).isEqualTo("served-model");
        assertThat(outcome.result().issues()).singleElement()
                .satisfies(issue -> assertThat(issue.startLine()).isEqualTo(2));
        verify(provider, times(1)).complete(any());
    }

    @Test
    void asksAgainOnceWhenTheFirstReplyIsNotValidJson() {
        when(provider.complete(any()))
                .thenReturn(new LlmResponse("Sure! Here you go: {\"summary\": ", null))
                .thenReturn(new LlmResponse(VALID_REPLY, null));

        AiAnalyzer.Outcome outcome = analyzer.analyze(request(List.of()));

        assertThat(outcome.result().summary()).isEqualTo("Divides by zero.");
        assertThat(outcome.model()).isEqualTo("mock-model");

        ArgumentCaptor<LlmRequest> requests = ArgumentCaptor.forClass(LlmRequest.class);
        verify(provider, times(2)).complete(requests.capture());
        LlmRequest retry = requests.getAllValues().get(1);
        assertThat(retry.userPrompt())
                .startsWith(requests.getAllValues().get(0).userPrompt())
                .contains("Your previous reply could not be used");
        assertThat(retry.systemPrompt()).isEqualTo(requests.getAllValues().get(0).systemPrompt());
    }

    @Test
    void failsWithInvalidResponseWhenTheRetryIsAlsoUnusable() {
        when(provider.complete(any())).thenReturn(new LlmResponse("not json", null));

        assertThatThrownBy(() -> analyzer.analyze(request(List.of())))
                .isInstanceOfSatisfying(LlmException.class,
                        ex -> assertThat(ex.kind()).isEqualTo(LlmException.Kind.INVALID_RESPONSE));
        verify(provider, times(2)).complete(any());
    }

    @Test
    void propagatesProviderFailuresWithoutRetryingHere() {
        when(provider.complete(any())).thenThrow(new LlmException(LlmException.Kind.TIMEOUT, "timed out"));

        assertThatThrownBy(() -> analyzer.analyze(request(List.of())))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.kind()).isEqualTo(LlmException.Kind.TIMEOUT);
                    assertThat(ex.userMessage()).doesNotContain("timed out").contains("too long");
                });
        verify(provider, times(1)).complete(any());
    }

    @Test
    void discardsLineNumbersBeyondTheSubmittedCode() {
        String reply = VALID_REPLY.replace("\"startLine\": 2, \"endLine\": 2", "\"startLine\": 40, \"endLine\": 41");
        when(provider.complete(any())).thenReturn(new LlmResponse(reply, null));

        assertThat(analyzer.analyze(request(List.of())).result().issues().get(0).startLine()).isNull();
    }

    @Test
    void sendsStaticFindingsToTheModelAsEvidence() {
        when(provider.complete(any())).thenReturn(new LlmResponse(VALID_REPLY, null));
        StaticFinding finding = new StaticFinding(
                "semgrep", "codelens.java.division", "Possible division by zero", Severity.HIGH,
                IssueCategory.BUG, 2, 2);

        analyzer.analyze(request(List.of(finding)));

        ArgumentCaptor<LlmRequest> captor = ArgumentCaptor.forClass(LlmRequest.class);
        verify(provider).complete(captor.capture());
        assertThat(captor.getValue().userPrompt())
                .contains("codelens.java.division")
                .contains("Possible division by zero")
                .contains("evidence rather than ground truth");
    }

    private static AiAnalysisRequest request(List<StaticFinding> findings) {
        return new AiAnalysisRequest(Language.JAVA, AnalysisMode.FULL, AnalysisDepth.STANDARD, SOURCE, findings);
    }
}

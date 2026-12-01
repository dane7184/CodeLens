package com.codelens.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.codelens.support.IntegrationTest;
import com.codelens.support.TestUsers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** Runs the benchmark end to end with the offline demo provider. */
@IntegrationTest
class EvaluationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestUsers users;

    @Autowired
    private EvaluationDatasetRepository datasetRepository;

    @Test
    void datasetHasTheTenDefinedCasesInOrder() throws Exception {
        String token = users.register();

        mockMvc.perform(get("/api/v1/evaluations/datasets").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(10))
                .andExpect(jsonPath("$.data[0].id").value("java-null-dereference"))
                .andExpect(jsonPath("$.data[0].language").value("JAVA"))
                .andExpect(jsonPath("$.data[0].expectedStartLine").value(13))
                .andExpect(jsonPath("$.data[0].sourceCode").isNotEmpty())
                .andExpect(jsonPath("$.data[0].correctedReferenceCode").isNotEmpty())
                .andExpect(jsonPath("$.data[0].expectedDetected").value(true))
                .andExpect(jsonPath("$.data[2].title").value("SQL injection"))
                .andExpect(jsonPath("$.data[9].id").value("js-exposed-secret"));
    }

    @Test
    void everyReferenceFixPassesItsOwnChecksAndEveryOriginalFailsThem() throws Exception {
        List<EvaluationDataset> cases = datasetRepository.findAllByOrderBySortOrderAsc();
        assertThat(cases).hasSize(10);

        for (EvaluationDataset dataset : cases) {
            FixChecks checks = objectMapper.readValue(dataset.getFixChecks(), FixChecks.class);
            MatchRules rules = objectMapper.readValue(dataset.getMatchRules(), MatchRules.class);

            assertThat(rules.required()).as("required keywords of %s", dataset.getId()).isNotEmpty();
            assertThat(checks.mustMatch()).as("fix checks of %s", dataset.getId()).isNotEmpty();
            checks.mustMatch().forEach(Pattern::compile);
            checks.mustNotMatch().forEach(Pattern::compile);

            assertThat(FixValidator.validate(checks, List.of(dataset.getCorrectedReferenceCode())).validated())
                    .as("reference fix of %s", dataset.getId()).isTrue();
            assertThat(FixValidator.validate(checks, List.of(dataset.getSourceCode())).validated())
                    .as("defective source of %s", dataset.getId()).isFalse();
        }
    }

    @Test
    void runCompletesAndItsTotalsAreConsistent() throws Exception {
        String token = users.register();

        String started = mockMvc.perform(post("/api/v1/evaluations/run").header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("RUNNING"))
                .andExpect(jsonPath("$.data.totalCases").value(10))
                .andReturn().getResponse().getContentAsString();
        String runId = objectMapper.readTree(started).path("data").path("id").asText();

        JsonNode[] holder = new JsonNode[1];
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(100)).until(() -> {
            String body = mockMvc.perform(get("/api/v1/evaluations/runs/" + runId)
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            holder[0] = objectMapper.readTree(body).path("data");
            return !holder[0].path("status").asText().equals("RUNNING");
        });
        JsonNode run = holder[0];

        assertThat(run.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(run.path("completedCases").asInt()).isEqualTo(10);
        assertThat(run.path("demoProvider").asBoolean()).isTrue();
        assertThat(run.path("cases")).hasSize(10);

        int truePositives = run.path("truePositives").asInt();
        int falseNegatives = run.path("falseNegatives").asInt();
        int falsePositives = run.path("falsePositives").asInt();
        assertThat(truePositives + falseNegatives).isEqualTo(10);

        // The stored metrics are exactly what the formulas give for the stored counts.
        EvaluationMetrics expected = EvaluationMetrics.of(truePositives, falsePositives, falseNegatives);
        assertThat(run.path("detectionRate").asDouble()).isEqualTo(expected.detectionRate());
        if (expected.precision() == null) {
            assertThat(run.path("precision").isNull()).isTrue();
        } else {
            assertThat(run.path("precision").asDouble()).isEqualTo(expected.precision());
            assertThat(run.path("f1Score").asDouble()).isEqualTo(expected.f1Score());
        }

        // Per-case rows add up to the run totals.
        int detected = 0;
        int caseFalsePositives = 0;
        for (JsonNode item : run.path("cases")) {
            String outcome = item.path("outcome").asText();
            assertThat(outcome).isIn("DETECTED", "MISSED");
            if (outcome.equals("DETECTED")) {
                detected++;
                assertThat(item.path("matchedTitle").asText()).isNotBlank();
                assertThat(item.path("matchedStartLine").isInt()).isTrue();
                assertThat(item.path("fixValidated").isBoolean()).isTrue();
            } else {
                assertThat(item.path("matchedTitle").isNull()).isTrue();
                assertThat(item.path("fixValidated").isNull()).isTrue();
            }
            caseFalsePositives += item.path("falsePositives").asInt();
        }
        assertThat(detected).isEqualTo(truePositives);
        assertThat(caseFalsePositives).isEqualTo(falsePositives);
        assertThat(run.path("fixesAttempted").asInt()).isEqualTo(truePositives);

        mockMvc.perform(get("/api/v1/evaluations/runs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(runId))
                .andExpect(jsonPath("$.data[0].cases").doesNotExist());
    }

    @Test
    void evaluationEndpointsRequireAuthenticationAndKnownIds() throws Exception {
        mockMvc.perform(get("/api/v1/evaluations/datasets")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/evaluations/run")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/evaluations/runs/" + UUID.randomUUID())
                        .header("Authorization", "Bearer " + users.register()))
                .andExpect(status().isNotFound());
    }
}

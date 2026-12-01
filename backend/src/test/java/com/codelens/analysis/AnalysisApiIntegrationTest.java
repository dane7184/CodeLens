package com.codelens.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.codelens.analysis.persistence.AnalysisRepository;
import com.codelens.support.IntegrationTest;
import com.codelens.support.TestUsers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * End-to-end through HTTP with the offline demo provider, so no test needs a
 * model API. Static analyzers are disabled in the test profile.
 */
@IntegrationTest
class AnalysisApiIntegrationTest {

    private static final String JAVA_SOURCE = """
            public class Users {
                public boolean isAdmin(String role) {
                    return role == "admin";
                }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TestUsers users;

    @Autowired
    private AnalysisRepository analysisRepository;

    @Test
    void submitReturnsAcceptedThenTheAnalysisCompletesWithFindings() throws Exception {
        String token = users.register();

        JsonNode created = submit(token, JAVA_SOURCE, "JAVA", "FULL", "Users.java");
        assertThat(created.path("status").asText()).isIn("PENDING", "RUNNING", "COMPLETED");
        assertThat(created.path("title").asText()).isEqualTo("Users.java");

        JsonNode done = awaitFinished(token, created.path("id").asText());

        assertThat(done.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(done.path("stage").asText()).isEqualTo("DONE");
        assertThat(done.path("sourceCode").asText()).isEqualTo(JAVA_SOURCE);
        assertThat(done.path("summary").asText()).isNotBlank();
        assertThat(done.path("demoProvider").asBoolean()).isTrue();
        assertThat(done.path("llmProvider").asText()).isEqualTo("demo");
        assertThat(done.path("completedAt").asText()).isNotBlank();

        JsonNode issue = done.path("issues").get(0);
        assertThat(issue.path("title").asText()).contains("==");
        assertThat(issue.path("severity").asText()).isEqualTo("HIGH");
        assertThat(issue.path("startLine").asInt()).isEqualTo(3);
        assertThat(issue.path("sourceType").asText()).isEqualTo("AI");
        assertThat(issue.path("confidence").asDouble()).isBetween(0.0, 1.0);
        assertThat(done.path("severityCounts").path("HIGH").asInt()).isEqualTo(1);
        assertThat(done.path("explanation").path("components").isArray()).isTrue();
    }

    @Test
    void explainModeReturnsNoIssues() throws Exception {
        String token = users.register();

        JsonNode created = submit(token, JAVA_SOURCE, "JAVA", "EXPLAIN", null);
        JsonNode done = awaitFinished(token, created.path("id").asText());

        assertThat(done.path("status").asText()).isEqualTo("COMPLETED");
        assertThat(done.path("issues")).isEmpty();
        assertThat(done.path("title").asText()).isEqualTo("public class Users {");
    }

    @Test
    void rejectsInvalidRequests() throws Exception {
        String token = users.register();

        mockMvc.perform(post("/api/v1/analyses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceCode\": \"\", \"mode\": \"FULL\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details.length()").value(2));

        mockMvc.perform(post("/api/v1/analyses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceCode\": \"x = 1\", \"language\": \"COBOL\", \"mode\": \"FULL\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));

        mockMvc.perform(post("/api/v1/analyses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of(
                                "sourceCode", "x".repeat(60_000), "language", "PYTHON", "mode", "FULL"))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("SOURCE_TOO_LARGE"));
    }

    @Test
    void submittingRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/analyses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("sourceCode", "x = 1", "language", "PYTHON", "mode", "FULL"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aUserCannotReadOrDeleteAnotherUsersAnalysis() throws Exception {
        String owner = users.register();
        String intruder = users.register();
        String id = submit(owner, JAVA_SOURCE, "JAVA", "FULL", null).path("id").asText();
        awaitFinished(owner, id);

        // Indistinguishable from an id that does not exist.
        mockMvc.perform(get("/api/v1/analyses/" + id).header("Authorization", "Bearer " + intruder))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
        mockMvc.perform(delete("/api/v1/analyses/" + id).header("Authorization", "Bearer " + intruder))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/analyses/" + UUID.randomUUID()).header("Authorization", "Bearer " + intruder))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/analyses").header("Authorization", "Bearer " + intruder))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(0));
        mockMvc.perform(get("/api/v1/analyses/stats").header("Authorization", "Bearer " + intruder))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAnalyses").value(0))
                .andExpect(jsonPath("$.data.totalIssues").value(0));

        // The owner still has it.
        mockMvc.perform(get("/api/v1/analyses/" + id).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk());
    }

    @Test
    void ownerCanDeleteAnAnalysisAndItsIssues() throws Exception {
        String token = users.register();
        String id = submit(token, JAVA_SOURCE, "JAVA", "FULL", null).path("id").asText();
        awaitFinished(token, id);

        mockMvc.perform(delete("/api/v1/analyses/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/analyses/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
        assertThat(analysisRepository.findById(UUID.fromString(id))).isEmpty();
        assertThat(analysisRepository.countIssuesBySeverityFor(java.util.List.of(UUID.fromString(id)))).isEmpty();
    }

    @Test
    void historyCanBeSearchedAndFiltered() throws Exception {
        String token = users.register();
        String javaId = submit(token, JAVA_SOURCE, "JAVA", "FULL", "Users.java").path("id").asText();
        String pythonId = submit(token, "def add(item, bucket=[]):\n    bucket.append(item)\n    return bucket\n",
                "PYTHON", "BUGS", "bucket.py").path("id").asText();
        awaitFinished(token, javaId);
        awaitFinished(token, pythonId);

        mockMvc.perform(get("/api/v1/analyses").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2))
                // Newest first, and list rows never carry the source code.
                .andExpect(jsonPath("$.data.items[0].id").value(pythonId))
                .andExpect(jsonPath("$.data.items[0].sourceCode").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].severityCounts.MEDIUM").value(1));

        mockMvc.perform(get("/api/v1/analyses").param("language", "JAVA").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(javaId));

        // Matches the title...
        mockMvc.perform(get("/api/v1/analyses").param("q", "BUCKET").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(pythonId));
        // ...and the source code.
        mockMvc.perform(get("/api/v1/analyses").param("q", "isAdmin").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(javaId));
        // LIKE wildcards in the search text are literal.
        mockMvc.perform(get("/api/v1/analyses").param("q", "%").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.totalItems").value(0));

        String today = LocalDate.now().toString();
        mockMvc.perform(get("/api/v1/analyses").param("from", today).param("to", today)
                        .param("tz", java.time.ZoneId.systemDefault().getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.totalItems").value(2));
        mockMvc.perform(get("/api/v1/analyses").param("to", LocalDate.now().minusDays(2).toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.totalItems").value(0));
        mockMvc.perform(get("/api/v1/analyses").param("from", "2026-02-01").param("to", "2026-01-01")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_DATE_RANGE"));

        mockMvc.perform(get("/api/v1/analyses").param("size", "1").param("page", "1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(javaId))
                .andExpect(jsonPath("$.data.totalPages").value(2));
    }

    @Test
    void statsSummarizeOnlyTheUsersOwnAnalyses() throws Exception {
        String token = users.register();
        awaitFinished(token, submit(token, JAVA_SOURCE, "JAVA", "FULL", null).path("id").asText());
        awaitFinished(token, submit(token, JAVA_SOURCE, "JAVA", "FULL", null).path("id").asText());

        mockMvc.perform(get("/api/v1/analyses/stats").param("days", "7").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalAnalyses").value(2))
                .andExpect(jsonPath("$.data.totalIssues").value(2))
                .andExpect(jsonPath("$.data.highIssues").value(2))
                .andExpect(jsonPath("$.data.criticalIssues").value(0))
                .andExpect(jsonPath("$.data.languages[0].language").value("JAVA"))
                .andExpect(jsonPath("$.data.languages[0].count").value(2))
                .andExpect(jsonPath("$.data.activity.length()").value(7))
                .andExpect(jsonPath("$.data.activity[6].count").value(2));
    }

    private JsonNode submit(String token, String source, String language, String mode, String title)
            throws Exception {
        Map<String, Object> body = new java.util.HashMap<>(Map.of(
                "sourceCode", source, "language", language, "mode", mode));
        if (title != null) {
            body.put("title", title);
        }
        String response = mockMvc.perform(post("/api/v1/analyses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data");
    }

    private JsonNode awaitFinished(String token, String id) {
        JsonNode[] holder = new JsonNode[1];
        await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(50)).until(() -> {
            String response = mockMvc.perform(get("/api/v1/analyses/" + id).header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            holder[0] = objectMapper.readTree(response).path("data");
            String status = holder[0].path("status").asText();
            return status.equals("COMPLETED") || status.equals("FAILED");
        });
        return holder[0];
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}

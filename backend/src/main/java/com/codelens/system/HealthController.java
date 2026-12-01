package com.codelens.system;

import com.codelens.ai.AiAnalyzer;
import com.codelens.ai.LlmProvider;
import com.codelens.common.api.ApiResponse;
import com.codelens.staticanalysis.StaticAnalysisService;
import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    public record LlmInfo(String provider, String model, boolean demo) {
    }

    public record HealthResponse(
            String status,
            String database,
            String version,
            LlmInfo llm,
            List<String> staticAnalyzers,
            Instant time) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final AiAnalyzer aiAnalyzer;
    private final StaticAnalysisService staticAnalysisService;
    private final String version;

    public HealthController(
            DataSource dataSource,
            AiAnalyzer aiAnalyzer,
            StaticAnalysisService staticAnalysisService,
            ObjectProvider<BuildProperties> buildProperties) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
        this.aiAnalyzer = aiAnalyzer;
        this.staticAnalysisService = staticAnalysisService;
        BuildProperties build = buildProperties.getIfAvailable();
        this.version = build != null ? build.getVersion() : "dev";
    }

    @GetMapping
    public ResponseEntity<ApiResponse<HealthResponse>> health() {
        boolean databaseUp = isDatabaseUp();
        LlmProvider provider = aiAnalyzer.provider();
        HealthResponse body = new HealthResponse(
                databaseUp ? "UP" : "DEGRADED",
                databaseUp ? "UP" : "DOWN",
                version,
                new LlmInfo(provider.name(), provider.model(), provider.isDemo()),
                staticAnalysisService.availableAnalyzers(),
                Instant.now());
        return ResponseEntity.status(databaseUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.ok(body));
    }

    private boolean isDatabaseUp() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}

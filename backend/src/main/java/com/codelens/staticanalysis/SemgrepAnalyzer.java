package com.codelens.staticanalysis;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.staticanalysis.ProcessRunner.ProcessResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Runs Semgrep with the rules bundled in {@code resources/static/semgrep} plus
 * any extra configs from configuration. Semgrep matches patterns against the
 * parsed code; it does not run it.
 */
@Component
public class SemgrepAnalyzer implements StaticAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(SemgrepAnalyzer.class);
    private static final String BUNDLED_RULES = "static/semgrep/codelens-rules.yml";

    private final ProcessRunner processRunner;
    private final ObjectMapper objectMapper;
    private final CodeLensProperties.Semgrep settings;
    private final Duration timeout;
    private final ToolAvailability availability;

    private volatile Path rulesFile;

    public SemgrepAnalyzer(ProcessRunner processRunner, ObjectMapper objectMapper, CodeLensProperties properties) {
        this.processRunner = processRunner;
        this.objectMapper = objectMapper;
        this.settings = properties.staticAnalysis().semgrep();
        this.timeout = properties.staticAnalysis().timeout();
        this.availability = new ToolAvailability(this::probe);
    }

    @Override
    public String name() {
        return "semgrep";
    }

    @Override
    public boolean supports(Language language) {
        // Semgrep's SQL support is too limited to be useful here.
        return language != Language.SQL;
    }

    @Override
    public boolean isAvailable() {
        return settings.enabled() && availability.check();
    }

    @Override
    public List<StaticFinding> analyze(Language language, String sourceCode) {
        Path workDir = null;
        try {
            workDir = Files.createTempDirectory("codelens-semgrep-");
            Path input = workDir.resolve("input." + language.fileExtension());
            Files.writeString(input, sourceCode, StandardCharsets.UTF_8);

            List<String> command = new ArrayList<>(List.of(
                    settings.command(), "scan", "--json", "--quiet", "--metrics=off", "--disable-version-check",
                    "--no-git-ignore", "--config", bundledRules().toString()));
            for (String extra : settings.extraConfigs() == null ? List.<String>of() : settings.extraConfigs()) {
                if (!extra.isBlank()) {
                    command.add("--config");
                    command.add(extra.trim());
                }
            }
            command.add(input.toString());

            ProcessResult result = processRunner.run(command, workDir, null, timeout);
            // Exit code 1 means "findings present"; anything above is a failure.
            if (result.exitCode() > 1 || result.stdout().isBlank()) {
                throw new StaticAnalysisException(
                        "semgrep exited with code " + result.exitCode() + ": " + abbreviate(result.stderr()));
            }
            return parse(result.stdout());
        } catch (IOException ex) {
            throw new StaticAnalysisException("Could not prepare files for semgrep", ex);
        } finally {
            deleteQuietly(workDir);
        }
    }

    List<StaticFinding> parse(String json) {
        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new StaticAnalysisException("semgrep produced output that is not JSON", ex);
        }
        List<StaticFinding> findings = new ArrayList<>();
        for (JsonNode result : root.path("results")) {
            JsonNode extra = result.path("extra");
            JsonNode metadata = extra.path("metadata");
            String message = extra.path("message").asText("").strip();
            if (message.isEmpty()) {
                continue;
            }
            Integer start = positiveInt(result.path("start").path("line"));
            Integer end = positiveInt(result.path("end").path("line"));
            findings.add(new StaticFinding(
                    name(),
                    shortRuleId(result.path("check_id").asText("unknown")),
                    message,
                    severity(extra.path("severity").asText(""), metadata),
                    category(metadata),
                    start,
                    end != null ? end : start));
        }
        return findings;
    }

    private static Severity severity(String semgrepSeverity, JsonNode metadata) {
        // Bundled rules state the CodeLens severity directly.
        String explicit = metadata.path("codelens_severity").asText("");
        if (!explicit.isEmpty()) {
            try {
                return Severity.valueOf(explicit.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Fall through to the generic mapping.
            }
        }
        return switch (semgrepSeverity.toUpperCase(Locale.ROOT)) {
            case "CRITICAL" -> Severity.CRITICAL;
            case "ERROR", "HIGH" -> Severity.HIGH;
            case "WARNING", "MEDIUM" -> Severity.MEDIUM;
            case "INFO", "LOW" -> Severity.LOW;
            default -> Severity.MEDIUM;
        };
    }

    private static IssueCategory category(JsonNode metadata) {
        String value = metadata.path("codelens_category").asText(metadata.path("category").asText(""));
        String key = value.toUpperCase(Locale.ROOT).replace('-', '_');
        try {
            return IssueCategory.valueOf(key);
        } catch (IllegalArgumentException ex) {
            return switch (key) {
                case "CORRECTNESS" -> IssueCategory.BUG;
                case "BEST_PRACTICE", "MAINTAINABILITY" -> IssueCategory.CODE_QUALITY;
                default -> IssueCategory.SECURITY;
            };
        }
    }

    /** Semgrep prefixes rule ids with the directory path of the config file. */
    private static String shortRuleId(String checkId) {
        int marker = checkId.indexOf("codelens.");
        return marker >= 0 ? checkId.substring(marker) : checkId;
    }

    private static Integer positiveInt(JsonNode node) {
        return node.isInt() && node.intValue() > 0 ? node.intValue() : null;
    }

    private boolean probe() {
        try {
            ProcessResult result = processRunner.run(
                    List.of(settings.command(), "--version"), null, null, Duration.ofSeconds(20));
            if (result.exitCode() == 0) {
                log.info("Semgrep {} is available", result.stdout().strip());
                return true;
            }
        } catch (StaticAnalysisException ex) {
            log.info("Semgrep is not available ({}). Its findings will be skipped.", ex.getMessage());
        }
        return false;
    }

    /** Copies the bundled rules out of the jar once, since Semgrep needs a real file. */
    private Path bundledRules() throws IOException {
        Path current = rulesFile;
        if (current != null && Files.exists(current)) {
            return current;
        }
        synchronized (this) {
            if (rulesFile == null || !Files.exists(rulesFile)) {
                Path dir = Files.createTempDirectory("codelens-semgrep-rules-");
                Path target = dir.resolve("codelens-rules.yml");
                try (InputStream in = new ClassPathResource(BUNDLED_RULES).getInputStream()) {
                    Files.copy(in, target);
                }
                target.toFile().deleteOnExit();
                dir.toFile().deleteOnExit();
                rulesFile = target;
            }
            return rulesFile;
        }
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // Temp files are cleaned up by the OS eventually.
        }
    }

    private static String abbreviate(String text) {
        String stripped = text == null ? "" : text.strip();
        return stripped.length() > 300 ? stripped.substring(0, 300) + "…" : stripped;
    }
}

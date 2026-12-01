package com.codelens.staticanalysis;

import com.codelens.analysis.model.IssueCategory;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.model.Severity;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.staticanalysis.ProcessRunner.ProcessResult;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs ESLint on JavaScript and TypeScript. The code is passed on stdin and
 * linted with the fixed config in the ESLint tool directory; project config
 * files and plugins named by the submitted code are never loaded.
 */
@Component
public class EslintAnalyzer implements StaticAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(EslintAnalyzer.class);

    private record RuleInfo(IssueCategory category, Severity severity) {
    }

    /** Category and severity per rule. Rules not listed use the ESLint level. */
    private static final Map<String, RuleInfo> RULES = Map.ofEntries(
            Map.entry("no-eval", new RuleInfo(IssueCategory.SECURITY, Severity.HIGH)),
            Map.entry("no-implied-eval", new RuleInfo(IssueCategory.SECURITY, Severity.HIGH)),
            Map.entry("no-new-func", new RuleInfo(IssueCategory.SECURITY, Severity.HIGH)),
            Map.entry("no-async-promise-executor", new RuleInfo(IssueCategory.ASYNC, Severity.MEDIUM)),
            Map.entry("require-await", new RuleInfo(IssueCategory.ASYNC, Severity.LOW)),
            Map.entry("no-await-in-loop", new RuleInfo(IssueCategory.PERFORMANCE, Severity.LOW)),
            Map.entry("no-promise-executor-return", new RuleInfo(IssueCategory.ASYNC, Severity.MEDIUM)),
            Map.entry("require-atomic-updates", new RuleInfo(IssueCategory.ASYNC, Severity.MEDIUM)),
            Map.entry("eqeqeq", new RuleInfo(IssueCategory.BUG, Severity.LOW)),
            Map.entry("use-isnan", new RuleInfo(IssueCategory.BUG, Severity.MEDIUM)),
            Map.entry("valid-typeof", new RuleInfo(IssueCategory.BUG, Severity.MEDIUM)),
            Map.entry("no-self-compare", new RuleInfo(IssueCategory.LOGIC, Severity.MEDIUM)),
            Map.entry("no-constant-condition", new RuleInfo(IssueCategory.LOGIC, Severity.MEDIUM)),
            Map.entry("no-constant-binary-expression", new RuleInfo(IssueCategory.LOGIC, Severity.MEDIUM)),
            Map.entry("no-unreachable", new RuleInfo(IssueCategory.LOGIC, Severity.MEDIUM)),
            Map.entry("no-unmodified-loop-condition", new RuleInfo(IssueCategory.LOGIC, Severity.MEDIUM)),
            Map.entry("no-dupe-keys", new RuleInfo(IssueCategory.BUG, Severity.MEDIUM)),
            Map.entry("no-dupe-else-if", new RuleInfo(IssueCategory.LOGIC, Severity.MEDIUM)),
            Map.entry("no-duplicate-case", new RuleInfo(IssueCategory.LOGIC, Severity.MEDIUM)),
            Map.entry("no-fallthrough", new RuleInfo(IssueCategory.LOGIC, Severity.LOW)),
            Map.entry("no-cond-assign", new RuleInfo(IssueCategory.BUG, Severity.MEDIUM)),
            Map.entry("no-unsafe-optional-chaining", new RuleInfo(IssueCategory.BUG, Severity.HIGH)),
            Map.entry("no-unsafe-finally", new RuleInfo(IssueCategory.BUG, Severity.MEDIUM)),
            Map.entry("no-loss-of-precision", new RuleInfo(IssueCategory.BUG, Severity.MEDIUM)),
            Map.entry("array-callback-return", new RuleInfo(IssueCategory.BUG, Severity.MEDIUM)),
            Map.entry("no-unused-vars", new RuleInfo(IssueCategory.CODE_QUALITY, Severity.INFO)),
            Map.entry("@typescript-eslint/no-unused-vars", new RuleInfo(IssueCategory.CODE_QUALITY, Severity.INFO)),
            Map.entry("@typescript-eslint/no-explicit-any", new RuleInfo(IssueCategory.TYPE_SAFETY, Severity.LOW)),
            Map.entry("@typescript-eslint/no-non-null-assertion", new RuleInfo(IssueCategory.TYPE_SAFETY, Severity.MEDIUM)),
            Map.entry("@typescript-eslint/consistent-type-assertions",
                    new RuleInfo(IssueCategory.TYPE_SAFETY, Severity.MEDIUM)),
            Map.entry("@typescript-eslint/ban-ts-comment", new RuleInfo(IssueCategory.TYPE_SAFETY, Severity.LOW)));

    private final ProcessRunner processRunner;
    private final ObjectMapper objectMapper;
    private final CodeLensProperties.Eslint settings;
    private final Duration timeout;
    private final ToolAvailability availability;

    public EslintAnalyzer(ProcessRunner processRunner, ObjectMapper objectMapper, CodeLensProperties properties) {
        this.processRunner = processRunner;
        this.objectMapper = objectMapper;
        this.settings = properties.staticAnalysis().eslint();
        this.timeout = properties.staticAnalysis().timeout();
        this.availability = new ToolAvailability(this::probe);
    }

    @Override
    public String name() {
        return "eslint";
    }

    @Override
    public boolean supports(Language language) {
        return language == Language.JAVASCRIPT || language == Language.TYPESCRIPT;
    }

    @Override
    public boolean isAvailable() {
        return settings.enabled() && availability.check();
    }

    @Override
    public List<StaticFinding> analyze(Language language, String sourceCode) {
        Path directory = toolDirectory();
        // The .tsx / .jsx names let the parser accept JSX as well as plain code.
        String fileName = language == Language.TYPESCRIPT ? "input.tsx" : "input.jsx";
        List<String> command = List.of(
                settings.nodeCommand(),
                eslintScript(directory).toString(),
                "--stdin",
                "--stdin-filename", fileName,
                "--format", "json",
                "--config", directory.resolve("eslint.config.mjs").toString(),
                "--no-warn-ignored");

        ProcessResult result = processRunner.run(command, directory, sourceCode, timeout);
        // Exit code 1 means lint errors were found; 2 is a crash or config problem.
        if (result.exitCode() > 1 || result.stdout().isBlank()) {
            String detail = result.stderr().strip();
            throw new StaticAnalysisException("eslint exited with code " + result.exitCode()
                    + (detail.isEmpty() ? "" : ": " + detail.substring(0, Math.min(300, detail.length()))));
        }
        return parse(result.stdout());
    }

    List<StaticFinding> parse(String json) {
        JsonNode root;
        try {
            root = objectMapper.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new StaticAnalysisException("eslint produced output that is not JSON", ex);
        }
        List<StaticFinding> findings = new ArrayList<>();
        for (JsonNode file : root) {
            for (JsonNode message : file.path("messages")) {
                String ruleId = message.path("ruleId").asText("");
                // Messages without a rule are parse errors: the code may simply be
                // a fragment, which is not a finding about the code's behavior.
                if (ruleId.isEmpty() || message.path("fatal").asBoolean(false)) {
                    continue;
                }
                RuleInfo info = RULES.get(ruleId);
                boolean isError = message.path("severity").asInt(1) >= 2;
                Integer start = message.path("line").isInt() ? message.path("line").intValue() : null;
                Integer end = message.path("endLine").isInt() ? message.path("endLine").intValue() : start;
                findings.add(new StaticFinding(
                        name(),
                        ruleId,
                        message.path("message").asText("").strip(),
                        info != null ? info.severity() : (isError ? Severity.MEDIUM : Severity.LOW),
                        info != null ? info.category() : IssueCategory.CODE_QUALITY,
                        start,
                        end));
            }
        }
        return findings;
    }

    private Path toolDirectory() {
        return Path.of(settings.directory()).toAbsolutePath().normalize();
    }

    private static Path eslintScript(Path directory) {
        return directory.resolve("node_modules").resolve("eslint").resolve("bin").resolve("eslint.js");
    }

    private boolean probe() {
        Path directory = toolDirectory();
        if (!Files.isRegularFile(eslintScript(directory))
                || !Files.isRegularFile(directory.resolve("eslint.config.mjs"))) {
            log.info("ESLint is not installed in {} (run npm ci there). Its findings will be skipped.", directory);
            return false;
        }
        try {
            ProcessResult result = processRunner.run(
                    List.of(settings.nodeCommand(), "--version"), null, null, Duration.ofSeconds(15));
            if (result.exitCode() == 0) {
                log.info("ESLint is available (node {})", result.stdout().strip());
                return true;
            }
        } catch (StaticAnalysisException ex) {
            log.info("Node.js is not available ({}). ESLint findings will be skipped.", ex.getMessage());
        }
        return false;
    }
}

package com.codelens.ai.provider;

import com.codelens.ai.LlmException;
import com.codelens.ai.LlmProvider;
import com.codelens.ai.LlmRequest;
import com.codelens.ai.LlmResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline stand-in for a language model, used when no provider is configured
 * so the application can be run and demonstrated without an API key.
 *
 * <p>It is not a model. It lists the declarations it can recognize and applies
 * a small set of pattern rules, then answers in the same JSON shape a real
 * provider would. Its output is labelled as demo output everywhere it is shown,
 * and it should not be used to judge what an actual model can do.
 */
public class DemoLlmProvider implements LlmProvider {

    public static final String NAME = "demo";
    private static final String MODEL = "pattern-rules";

    private record Rule(
            Pattern pattern,
            String title,
            String category,
            String severity,
            double confidence,
            String description,
            String rootCause,
            String impact,
            String suggestedFix) {
    }

    private record Declaration(String kind, String name, int line) {
    }

    private static final Map<String, List<Rule>> RULES = Map.of(
            "JAVA", List.of(
                    rule("\"\\s*(select|insert|update|delete)\\b[^\"]*\"\\s*\\+", Pattern.CASE_INSENSITIVE,
                            "Potential SQL injection", "SECURITY", "CRITICAL", 0.85,
                            "A SQL statement is assembled by concatenating a value into the query string.",
                            "Concatenation places the value inside the SQL text, so it is parsed as part of the statement.",
                            "If the value is influenced by a caller, they can change the query and read or modify other data.",
                            "Use a PreparedStatement with ? placeholders and bind the value as a parameter."),
                    rule("(\\b\\w+(\\(\\))?\\s*[!=]=\\s*\"|\"\\s*[!=]=\\s*\\w)", 0,
                            "String compared with == instead of equals()", "BUG", "HIGH", 0.9,
                            "A string is compared using a reference comparison operator.",
                            "In Java, == on objects compares references. Two strings with the same characters can be different objects.",
                            "The comparison can be false for equal text, sending execution down the wrong branch.",
                            "Compare contents with equals(), putting the constant first to stay null-safe."),
                    rule("(password|secret|api_?key|token)\\w*\\s*=\\s*\"[^\"]{8,}\"", Pattern.CASE_INSENSITIVE,
                            "Potential hardcoded credential", "SECURITY", "HIGH", 0.7,
                            "A value that looks like a credential is written directly in the source.",
                            "String literals are stored in the compiled class and in version control.",
                            "Anyone who can read the code or the artifact can use the credential.",
                            "Load the value from configuration or a secret store at runtime.")),
            "JAVASCRIPT", List.of(
                    rule("<=\\s*[\\w.]+\\.length\\b", 0,
                            "Potential off-by-one array access", "BUG", "HIGH", 0.8,
                            "A loop runs while the index is less than or equal to the array length.",
                            "Valid indexes end at length - 1, so the final iteration reads an element that does not exist.",
                            "The extra read yields undefined, which can produce NaN or a TypeError later.",
                            "Use < instead of <= in the loop condition."),
                    rule("(password|secret|api_?key|token)\\w*\\s*[:=]\\s*['\"`][A-Za-z0-9_\\-./+=]{12,}['\"`]",
                            Pattern.CASE_INSENSITIVE,
                            "Potential exposed secret", "SECURITY", "HIGH", 0.75,
                            "A value that looks like a secret is written directly in the source.",
                            "Anything in a JavaScript source file is readable by whoever receives the file.",
                            "The secret can be extracted and used by anyone with access to the code or the bundle.",
                            "Keep the secret on the server and read it from the environment."),
                    rule("\\beval\\s*\\(", 0,
                            "Use of eval()", "SECURITY", "HIGH", 0.7,
                            "eval() executes a string as code.",
                            "The string is compiled and run with the privileges of the surrounding code.",
                            "If any part of the string comes from outside the program, it allows arbitrary code execution.",
                            "Replace eval with a data format parser such as JSON.parse, or a lookup table.")),
            "TYPESCRIPT", List.of(
                    rule("\\bas\\s+unknown\\s+as\\b|\\bas\\s+any\\b|JSON\\.parse\\([^)]*\\)\\s+as\\s+\\w+", 0,
                            "Unsafe type assertion", "TYPE_SAFETY", "MEDIUM", 0.75,
                            "A value is asserted to a type without checking that it has that shape.",
                            "Type assertions are erased at compile time, so nothing verifies the value at runtime.",
                            "If the data has a different shape, later property access fails or silently yields undefined.",
                            "Validate the value at runtime (a type guard or a schema) before treating it as the type."),
                    rule("<=\\s*[\\w.]+\\.length\\b", 0,
                            "Potential off-by-one array access", "BUG", "HIGH", 0.8,
                            "A loop runs while the index is less than or equal to the array length.",
                            "Valid indexes end at length - 1, so the final iteration reads an element that does not exist.",
                            "The extra read yields undefined, which can produce NaN or a TypeError later.",
                            "Use < instead of <= in the loop condition."),
                    rule("(password|secret|api_?key|token)\\w*\\s*[:=]\\s*['\"`][A-Za-z0-9_\\-./+=]{12,}['\"`]",
                            Pattern.CASE_INSENSITIVE,
                            "Potential exposed secret", "SECURITY", "HIGH", 0.75,
                            "A value that looks like a secret is written directly in the source.",
                            "Anything in a source file is readable by whoever receives the file.",
                            "The secret can be extracted and used by anyone with access to the code or the bundle.",
                            "Keep the secret on the server and read it from the environment.")),
            "PYTHON", List.of(
                    rule("def\\s+\\w+\\s*\\([^)]*=\\s*(\\[\\s*]|\\{\\s*}|set\\(\\)|list\\(\\)|dict\\(\\))", 0,
                            "Mutable default argument", "BUG", "MEDIUM", 0.9,
                            "A function parameter defaults to a mutable object.",
                            "Python evaluates default values once, when the function is defined, and reuses the same object.",
                            "State leaks between calls: values added in one call are still there in the next.",
                            "Default to None and create a new object inside the function."),
                    rule("^(?!\\s*with\\b).*\\b\\w+\\s*=\\s*open\\s*\\(", 0,
                            "File opened without a context manager", "RESOURCE_MANAGEMENT", "MEDIUM", 0.7,
                            "A file is opened and assigned to a variable outside a with statement.",
                            "Nothing guarantees close() runs, especially when an exception is raised first.",
                            "File handles leak, and buffered writes may never reach disk.",
                            "Open the file with \"with open(...) as f:\" so it is always closed."),
                    rule("\\b(eval|exec)\\s*\\(", 0,
                            "Use of eval() or exec()", "SECURITY", "HIGH", 0.7,
                            "A string is executed as Python code.",
                            "The interpreter runs the string with the full privileges of the program.",
                            "If any part of the string comes from outside the program, it allows arbitrary code execution.",
                            "Use a safe parser such as ast.literal_eval or json.loads, or an explicit dispatch table.")),
            "SQL", List.of(
                    rule("^\\s*(delete\\s+from|update)\\b(?![^;]*\\bwhere\\b)[^;]*;?\\s*$", Pattern.CASE_INSENSITIVE,
                            "Statement without a WHERE clause", "LOGIC", "HIGH", 0.6,
                            "An UPDATE or DELETE on this line has no WHERE clause.",
                            "Without a filter the statement applies to every row in the table.",
                            "All rows are changed or removed, which is rarely intended and hard to undo.",
                            "Add a WHERE clause that selects only the intended rows."),
                    rule("select\\s+\\*", Pattern.CASE_INSENSITIVE,
                            "SELECT * returns every column", "PERFORMANCE", "LOW", 0.5,
                            "The query selects all columns.",
                            "The result grows with the table definition and cannot use covering indexes.",
                            "More data is read and transferred than needed, and callers break when columns change.",
                            "List the columns the caller actually uses.")));

    private static final Map<String, List<Pattern>> DECLARATIONS = Map.of(
            "JAVA", List.of(
                    Pattern.compile("\\b(class|interface|enum|record)\\s+(\\w+)"),
                    Pattern.compile("(?:public|private|protected|static)\\s+[\\w<>\\[\\], ?]+\\s+(\\w+)\\s*\\([^;]*$")),
            "JAVASCRIPT", List.of(
                    Pattern.compile("\\b(class)\\s+(\\w+)"),
                    Pattern.compile("\\bfunction\\s*\\*?\\s+(\\w+)\\s*\\("),
                    Pattern.compile("\\b(?:const|let|var)\\s+(\\w+)\\s*=\\s*(?:async\\s*)?(?:\\([^)]*\\)|\\w+)\\s*=>")),
            "TYPESCRIPT", List.of(
                    Pattern.compile("\\b(class|interface|type|enum)\\s+(\\w+)"),
                    Pattern.compile("\\bfunction\\s*\\*?\\s+(\\w+)\\s*[(<]"),
                    Pattern.compile("\\b(?:const|let|var)\\s+(\\w+)\\s*=\\s*(?:async\\s*)?(?:\\([^)]*\\)|\\w+)\\s*(?::[^=]+)?=>")),
            "PYTHON", List.of(
                    Pattern.compile("^\\s*(class)\\s+(\\w+)"),
                    Pattern.compile("^\\s*(?:async\\s+)?def\\s+(\\w+)\\s*\\(")),
            "SQL", List.of(
                    Pattern.compile("(?i)\\bcreate\\s+(table|view|index)\\s+(?:if\\s+not\\s+exists\\s+)?(\\w+)")));

    private final ObjectMapper objectMapper;

    public DemoLlmProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String model() {
        return MODEL;
    }

    @Override
    public boolean isDemo() {
        return true;
    }

    @Override
    public LlmResponse complete(LlmRequest request) {
        Map<String, String> metadata = request.metadata();
        String source = metadata == null ? null : metadata.get("source");
        String language = metadata == null ? null : metadata.get("language");
        if (source == null || language == null) {
            throw new LlmException(LlmException.Kind.REJECTED, "The demo provider needs the source and language");
        }
        boolean explainOnly = "EXPLAIN".equals(metadata.get("mode"));
        String[] lines = source.split("\n", -1);
        List<Declaration> declarations = findDeclarations(language, lines);
        List<Map<String, Object>> issues = explainOnly ? List.of() : findIssues(language, lines);

        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("summary", summary(language, lines.length, declarations));
        reply.put("purpose", "Not available from the demo analyzer. It recognizes declarations and a few known "
                + "defect patterns; configure an LLM provider for an explanation of what the code is for.");
        reply.put("executionFlow", flow(declarations));
        reply.put("components", components(declarations));
        reply.put("issues", issues);
        reply.put("overallRecommendations", recommendations(issues));
        reply.put("correctedSource", null);
        try {
            return new LlmResponse(objectMapper.writeValueAsString(reply), MODEL);
        } catch (JsonProcessingException ex) {
            throw new LlmException(LlmException.Kind.INVALID_RESPONSE, "Could not serialize the demo reply", ex);
        }
    }

    private static List<Map<String, Object>> findIssues(String language, String[] lines) {
        List<Map<String, Object>> issues = new ArrayList<>();
        Set<String> reported = new LinkedHashSet<>();
        for (Rule rule : RULES.getOrDefault(language, List.of())) {
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                if (isComment(line) || !rule.pattern().matcher(line).find()) {
                    continue;
                }
                // One report per rule: repeats of the same pattern add noise, not information.
                if (!reported.add(rule.title())) {
                    break;
                }
                Map<String, Object> issue = new LinkedHashMap<>();
                issue.put("title", rule.title());
                issue.put("category", rule.category());
                issue.put("severity", rule.severity());
                issue.put("confidence", rule.confidence());
                issue.put("startLine", i + 1);
                issue.put("endLine", i + 1);
                issue.put("description", rule.description());
                issue.put("rootCause", rule.rootCause());
                issue.put("impact", rule.impact());
                issue.put("suggestedFix", rule.suggestedFix());
                issue.put("correctedCode", null);
                issues.add(issue);
            }
        }
        return issues;
    }

    private static List<Declaration> findDeclarations(String language, String[] lines) {
        List<Declaration> declarations = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < lines.length && declarations.size() < 25; i++) {
            if (isComment(lines[i])) {
                continue;
            }
            for (Pattern pattern : DECLARATIONS.getOrDefault(language, List.of())) {
                Matcher matcher = pattern.matcher(lines[i]);
                if (!matcher.find()) {
                    continue;
                }
                boolean hasKind = matcher.groupCount() == 2;
                String name = matcher.group(matcher.groupCount());
                String kind = hasKind ? matcher.group(1).toLowerCase() : "function";
                if (isKeyword(name) || !seen.add(kind + ":" + name)) {
                    continue;
                }
                declarations.add(new Declaration(kind, name, i + 1));
                break;
            }
        }
        return declarations;
    }

    private static String summary(String language, int lineCount, List<Declaration> declarations) {
        String display = com.codelens.analysis.model.Language.valueOf(language).displayName();
        StringBuilder text = new StringBuilder("Demo analysis of %d lines of %s code. ".formatted(lineCount, display));
        if (declarations.isEmpty()) {
            text.append("No named declarations were recognized.");
        } else {
            text.append("It declares ")
                    .append(String.join(", ", declarations.stream().limit(6).map(Declaration::name).toList()))
                    .append(declarations.size() > 6 ? " and others." : ".");
        }
        text.append(" This summary was produced by built-in pattern rules, not a language model.");
        return text.toString();
    }

    private static List<Map<String, Object>> flow(List<Declaration> declarations) {
        List<Map<String, Object>> steps = new ArrayList<>();
        for (Declaration declaration : declarations) {
            steps.add(Map.of(
                    "step", steps.size() + 1,
                    "description", "Line %d declares the %s %s.".formatted(
                            declaration.line(), declaration.kind(), declaration.name())));
        }
        return steps;
    }

    private static List<Map<String, Object>> components(List<Declaration> declarations) {
        return declarations.stream()
                .map(declaration -> Map.<String, Object>of(
                        "name", declaration.name(),
                        "description", "A %s declared on line %d.".formatted(declaration.kind(), declaration.line())))
                .toList();
    }

    private static List<String> recommendations(List<Map<String, Object>> issues) {
        List<String> recommendations = new ArrayList<>();
        if (!issues.isEmpty()) {
            recommendations.add("Review each potential issue above against how the code is actually called.");
        }
        recommendations.add("Configure an LLM provider (LLM_PROVIDER, LLM_API_KEY) for real explanations and deeper review.");
        return recommendations;
    }

    private static boolean isComment(String line) {
        String trimmed = line.strip();
        return trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("*")
                || trimmed.startsWith("/*") || trimmed.startsWith("--");
    }

    private static boolean isKeyword(String name) {
        return Set.of("if", "for", "while", "switch", "catch", "return", "new", "else").contains(name);
    }

    private static Rule rule(
            String regex,
            int flags,
            String title,
            String category,
            String severity,
            double confidence,
            String description,
            String rootCause,
            String impact,
            String suggestedFix) {
        return new Rule(Pattern.compile(regex, flags), title, category, severity, confidence,
                description, rootCause, impact, suggestedFix);
    }
}

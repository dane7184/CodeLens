package com.codelens.analysis.pipeline;

import com.codelens.ai.AiAnalysisResult;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.Severity;
import com.codelens.analysis.model.SourceType;
import com.codelens.staticanalysis.StaticFinding;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Normalizes AI and static findings into one list and merges duplicates.
 *
 * <p>A static finding and an AI issue are treated as the same defect when
 * their line ranges touch (within one line) and they either share a category
 * or describe it with overlapping vocabulary. The merged finding keeps the
 * AI's explanation, records the tool and rule, takes the higher severity and
 * is marked {@link SourceType#MERGED}. Everything else keeps its own source
 * type, so the origin of every finding stays visible.
 */
@Component
public class FindingMerger {

    private static final int LINE_TOLERANCE = 1;
    private static final int MIN_SHARED_WORDS = 2;

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "with", "that", "this", "from", "into", "can", "may", "are", "not", "use", "used",
            "using", "value", "values", "code", "potential", "possible", "instead", "without", "when", "which",
            "has", "have", "will", "could", "should", "line", "lines", "function", "method", "call", "called");

    public List<Finding> merge(
            List<AiAnalysisResult.Issue> aiIssues, List<StaticFinding> staticFindings, AnalysisMode mode) {
        List<Finding> merged = new ArrayList<>();
        for (AiAnalysisResult.Issue issue : aiIssues) {
            Finding finding = fromAi(issue);
            if (mode.includes(finding.category()) && !isDuplicate(merged, finding)) {
                merged.add(finding);
            }
        }

        for (StaticFinding staticFinding : staticFindings) {
            if (!mode.includes(staticFinding.category())) {
                continue;
            }
            Finding candidate = fromStatic(staticFinding);
            int match = indexOfSameDefect(merged, candidate);
            if (match >= 0) {
                merged.set(match, combine(merged.get(match), candidate));
            } else if (!isDuplicate(merged, candidate)) {
                merged.add(candidate);
            }
        }

        merged.sort(Comparator
                .comparing(Finding::severity)
                .thenComparing(finding -> finding.startLine() == null ? Integer.MAX_VALUE : finding.startLine())
                .thenComparing(Finding::title));
        return List.copyOf(merged);
    }

    static Finding fromAi(AiAnalysisResult.Issue issue) {
        return new Finding(
                issue.title(),
                issue.category(),
                issue.severity(),
                issue.confidence(),
                issue.startLine(),
                issue.endLine(),
                issue.description(),
                issue.rootCause(),
                issue.impact(),
                issue.suggestedFix(),
                issue.correctedCode(),
                SourceType.AI,
                null,
                null);
    }

    static Finding fromStatic(StaticFinding finding) {
        return new Finding(
                titleFrom(finding),
                finding.category(),
                finding.severity(),
                null,
                finding.startLine(),
                finding.endLine(),
                finding.message(),
                null,
                null,
                null,
                null,
                SourceType.STATIC,
                finding.tool(),
                finding.ruleId());
    }

    /** The AI's narrative plus the tool's identity; severity is the higher of the two. */
    private static Finding combine(Finding ai, Finding fromTool) {
        return new Finding(
                ai.title(),
                ai.category(),
                Severity.mostSevere(ai.severity(), fromTool.severity()),
                ai.confidence(),
                ai.startLine(),
                ai.endLine(),
                ai.description(),
                ai.rootCause(),
                ai.impact(),
                ai.suggestedFix(),
                ai.correctedCode(),
                SourceType.MERGED,
                ai.tool() != null ? ai.tool() : fromTool.tool(),
                ai.ruleId() != null ? ai.ruleId() : fromTool.ruleId());
    }

    private static int indexOfSameDefect(List<Finding> findings, Finding fromTool) {
        for (int i = 0; i < findings.size(); i++) {
            Finding existing = findings.get(i);
            if (existing.sourceType() == SourceType.STATIC || !existing.overlaps(fromTool, LINE_TOLERANCE)) {
                continue;
            }
            if (existing.category() == fromTool.category() || sharedWords(existing, fromTool) >= MIN_SHARED_WORDS) {
                return i;
            }
        }
        return -1;
    }

    /** Same source, same place and same title: the tool or model simply repeated itself. */
    private static boolean isDuplicate(List<Finding> findings, Finding candidate) {
        String title = normalize(candidate.title());
        return findings.stream().anyMatch(existing ->
                existing.sourceType() == candidate.sourceType()
                        && normalize(existing.title()).equals(title)
                        && java.util.Objects.equals(existing.startLine(), candidate.startLine()));
    }

    private static int sharedWords(Finding a, Finding b) {
        Set<String> words = words(a.title() + " " + a.description());
        words.retainAll(words(b.title() + " " + b.description() + " " + String.valueOf(b.ruleId())));
        return words.size();
    }

    private static Set<String> words(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(word -> word.length() > 2 && !STOP_WORDS.contains(word))
                .collect(Collectors.toCollection(HashSet::new));
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").strip();
    }

    /** A readable title from the rule id, e.g. {@code no-eval} becomes "No eval". */
    private static String titleFrom(StaticFinding finding) {
        String rule = finding.ruleId() == null ? "" : finding.ruleId();
        String name = rule.substring(Math.max(rule.lastIndexOf('.'), rule.lastIndexOf('/')) + 1)
                .replace('-', ' ')
                .replace('_', ' ')
                .strip();
        if (name.isEmpty()) {
            String message = finding.message();
            int end = message.indexOf('.');
            name = end > 0 && end <= 90 ? message.substring(0, end) : message.substring(0, Math.min(90, message.length()));
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}

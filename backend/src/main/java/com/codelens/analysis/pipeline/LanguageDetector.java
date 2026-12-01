package com.codelens.analysis.pipeline;

import com.codelens.analysis.model.Language;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Lightweight heuristic language detection, used to warn when the selected
 * language does not look like the submitted code. It scores language-specific
 * markers; it does not parse.
 */
@Component
public class LanguageDetector {

    private record Marker(Pattern pattern, int weight) {
        static Marker of(String regex, int weight) {
            return new Marker(Pattern.compile(regex, Pattern.MULTILINE | Pattern.CASE_INSENSITIVE), weight);
        }

        static Marker exact(String regex, int weight) {
            return new Marker(Pattern.compile(regex, Pattern.MULTILINE), weight);
        }
    }

    private static final Map<Language, List<Marker>> MARKERS = new EnumMap<>(Language.class);

    static {
        MARKERS.put(Language.JAVA, List.of(
                Marker.exact("^\\s*(public|private|protected)\\s+(static\\s+)?(final\\s+)?[\\w<>\\[\\], ]+\\s+\\w+\\s*\\(", 3),
                Marker.exact("^\\s*(public\\s+)?(final\\s+)?(class|interface|enum|record)\\s+\\w+", 2),
                Marker.exact("^\\s*import\\s+(java|javax|jakarta|org|com)\\.[\\w.]+;", 4),
                Marker.exact("^\\s*package\\s+[\\w.]+;", 4),
                Marker.exact("System\\.out\\.print|@Override|\\bnew\\s+\\w+<", 2),
                Marker.exact("\\b(String|int|long|boolean|double)\\s+\\w+\\s*(=|;)", 1)));
        MARKERS.put(Language.JAVASCRIPT, List.of(
                Marker.exact("\\b(const|let|var)\\s+\\w+\\s*=", 2),
                Marker.exact("\\bfunction\\s*\\w*\\s*\\(", 2),
                Marker.exact("=>\\s*[{(\\w]", 2),
                Marker.exact("\\b(require\\(|module\\.exports|console\\.log|document\\.|window\\.)", 3),
                Marker.exact("^\\s*(import|export)\\s+.*\\bfrom\\s+['\"]", 2),
                Marker.exact("\\b(async|await)\\b", 1)));
        MARKERS.put(Language.TYPESCRIPT, List.of(
                Marker.exact("^\\s*(export\\s+)?(interface|type)\\s+\\w+\\s*(=|\\{|<)", 4),
                Marker.exact("\\b\\w+\\s*:\\s*(string|number|boolean|unknown|any|void|never)\\b", 3),
                Marker.exact("\\bas\\s+(unknown|any|[A-Z]\\w+)\\b", 2),
                Marker.exact("\\b(const|let)\\s+\\w+\\s*(:|=)", 1),
                Marker.exact("=>\\s*[{(\\w]", 1),
                Marker.exact("\\b(Promise|Array|Record|Partial)<", 2),
                Marker.exact("^\\s*(import|export)\\s+.*\\bfrom\\s+['\"]", 1)));
        MARKERS.put(Language.PYTHON, List.of(
                Marker.exact("^\\s*def\\s+\\w+\\s*\\(.*\\)\\s*(->\\s*[^:]+)?:\\s*$", 4),
                Marker.exact("^\\s*class\\s+\\w+(\\(.*\\))?:\\s*$", 3),
                Marker.exact("^\\s*(from\\s+[\\w.]+\\s+)?import\\s+[\\w., ]+\\s*$", 2),
                Marker.exact("^\\s*(if|elif|else|for|while|try|except|with)\\b.*:\\s*$", 2),
                Marker.exact("\\b(self|None|True|False|print\\(|__name__)\\b", 2)));
        MARKERS.put(Language.SQL, List.of(
                Marker.of("^\\s*select\\b[\\s\\S]*?\\bfrom\\b", 4),
                Marker.of("^\\s*(insert\\s+into|update\\s+\\w+\\s+set|delete\\s+from)\\b", 4),
                Marker.of("^\\s*(create|alter|drop)\\s+(table|index|view|database)\\b", 4),
                Marker.of("\\b(where|group\\s+by|order\\s+by|inner\\s+join|left\\s+join)\\b", 1)));
    }

    /**
     * Returns the most likely language, or empty when the evidence is weak or
     * two languages score too closely to call.
     */
    public Optional<Language> detect(String source) {
        Map<Language, Integer> scores = score(source);
        Language best = null;
        int bestScore = 0;
        int runnerUp = 0;
        for (Map.Entry<Language, Integer> entry : scores.entrySet()) {
            if (entry.getValue() > bestScore) {
                runnerUp = bestScore;
                bestScore = entry.getValue();
                best = entry.getKey();
            } else if (entry.getValue() > runnerUp) {
                runnerUp = entry.getValue();
            }
        }
        if (best == null || bestScore < 4 || bestScore - runnerUp < 3) {
            return Optional.empty();
        }
        return Optional.of(best);
    }

    /**
     * A warning when the code confidently looks like a different language than
     * the one selected. JavaScript and TypeScript are treated as compatible
     * because TypeScript is a superset.
     */
    public Optional<String> mismatchWarning(Language selected, String source) {
        return detect(source)
                .filter(detected -> detected != selected && !areCompatible(selected, detected))
                .map(detected -> "This code looks like %s, but it was analyzed as %s. Results may be less accurate."
                        .formatted(detected.displayName(), selected.displayName()));
    }

    Map<Language, Integer> score(String source) {
        Map<Language, Integer> scores = new EnumMap<>(Language.class);
        for (Map.Entry<Language, List<Marker>> entry : MARKERS.entrySet()) {
            int total = 0;
            for (Marker marker : entry.getValue()) {
                if (marker.pattern().matcher(source).find()) {
                    total += marker.weight();
                }
            }
            scores.put(entry.getKey(), total);
        }
        return scores;
    }

    private static boolean areCompatible(Language a, Language b) {
        return isScript(a) && isScript(b);
    }

    private static boolean isScript(Language language) {
        return language == Language.JAVASCRIPT || language == Language.TYPESCRIPT;
    }
}

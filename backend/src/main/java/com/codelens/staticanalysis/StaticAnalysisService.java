package com.codelens.staticanalysis;

import com.codelens.analysis.model.Language;
import com.codelens.common.config.CodeLensProperties;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Runs every available analyzer that supports the language and collects the results. */
@Service
public class StaticAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(StaticAnalysisService.class);

    private final List<StaticAnalyzer> analyzers;
    private final boolean enabled;
    private final int maxFindings;

    public StaticAnalysisService(List<StaticAnalyzer> analyzers, CodeLensProperties properties) {
        this.analyzers = analyzers;
        this.enabled = properties.staticAnalysis().enabled();
        this.maxFindings = properties.staticAnalysis().maxFindings();
    }

    public StaticAnalysisReport analyze(Language language, String sourceCode) {
        if (!enabled) {
            return StaticAnalysisReport.empty();
        }
        List<StaticFinding> findings = new ArrayList<>();
        List<String> ran = new ArrayList<>();
        List<String> failed = new ArrayList<>();

        for (StaticAnalyzer analyzer : analyzers) {
            if (!analyzer.supports(language) || !analyzer.isAvailable()) {
                continue;
            }
            try {
                findings.addAll(analyzer.analyze(language, sourceCode));
                ran.add(analyzer.name());
            } catch (RuntimeException ex) {
                // A broken tool must not fail the analysis: the model still runs.
                log.warn("Static analyzer {} failed: {}", analyzer.name(), ex.getMessage());
                failed.add(analyzer.name());
            }
        }

        findings.sort(Comparator
                .comparing(StaticFinding::severity)
                .thenComparing(finding -> finding.startLine() == null ? Integer.MAX_VALUE : finding.startLine()));
        if (findings.size() > maxFindings) {
            findings = new ArrayList<>(findings.subList(0, maxFindings));
        }
        return new StaticAnalysisReport(List.copyOf(findings), List.copyOf(ran), List.copyOf(failed));
    }

    /** Names of the analyzers that are currently usable, for the health endpoint. */
    public List<String> availableAnalyzers() {
        if (!enabled) {
            return List.of();
        }
        return analyzers.stream().filter(StaticAnalyzer::isAvailable).map(StaticAnalyzer::name).toList();
    }
}

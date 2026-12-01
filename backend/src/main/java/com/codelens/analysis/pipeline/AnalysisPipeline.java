package com.codelens.analysis.pipeline;

import com.codelens.ai.AiAnalysisRequest;
import com.codelens.ai.AiAnalysisResult;
import com.codelens.ai.AiAnalyzer;
import com.codelens.analysis.model.AnalysisStage;
import com.codelens.staticanalysis.StaticAnalysisReport;
import com.codelens.staticanalysis.StaticAnalysisService;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The analysis pipeline. It only reads the submitted code: static analyzers
 * parse it, the model is sent it as text, and suggested fixes come back as
 * text. Nothing here executes the code or applies a fix.
 *
 * <ol>
 *   <li>Validate the submitted code.</li>
 *   <li>Check the selected language against the code.</li>
 *   <li>Run the available static analysis tools.</li>
 *   <li>Build the structured prompt.</li>
 *   <li>Send the code and tool findings to the model.</li>
 *   <li>Validate the returned JSON.</li>
 *   <li>Normalize the findings.</li>
 *   <li>Merge duplicates reported by more than one analyzer.</li>
 * </ol>
 *
 * Steps 4 to 6 live in {@link AiAnalyzer}; saving and returning the result
 * (steps 9 and 10) are the caller's job, which keeps this class free of
 * persistence so the evaluation runner can reuse it.
 */
@Component
public class AnalysisPipeline {

    private final SourceValidator sourceValidator;
    private final LanguageDetector languageDetector;
    private final StaticAnalysisService staticAnalysisService;
    private final AiAnalyzer aiAnalyzer;
    private final FindingMerger findingMerger;

    public AnalysisPipeline(
            SourceValidator sourceValidator,
            LanguageDetector languageDetector,
            StaticAnalysisService staticAnalysisService,
            AiAnalyzer aiAnalyzer,
            FindingMerger findingMerger) {
        this.sourceValidator = sourceValidator;
        this.languageDetector = languageDetector;
        this.staticAnalysisService = staticAnalysisService;
        this.aiAnalyzer = aiAnalyzer;
        this.findingMerger = findingMerger;
    }

    public PipelineResult run(PipelineRequest request, StageListener listener) {
        listener.onStage(AnalysisStage.VALIDATING);
        String source = sourceValidator.validate(request.sourceCode());
        List<String> warnings = new ArrayList<>();
        languageDetector.mismatchWarning(request.language(), source).ifPresent(warnings::add);

        StaticAnalysisReport staticReport = StaticAnalysisReport.empty();
        if (request.mode().detectsIssues()) {
            listener.onStage(AnalysisStage.STATIC_ANALYSIS);
            staticReport = staticAnalysisService.analyze(request.language(), source);
            for (String tool : staticReport.toolsFailed()) {
                warnings.add("The static analyzer %s could not be run, so its findings are missing.".formatted(tool));
            }
        }

        listener.onStage(AnalysisStage.AI_ANALYSIS);
        AiAnalyzer.Outcome outcome = aiAnalyzer.analyze(new AiAnalysisRequest(
                request.language(), request.mode(), request.depth(), source, staticReport.findings()));
        AiAnalysisResult ai = outcome.result();

        listener.onStage(AnalysisStage.MERGING);
        List<Finding> findings = request.mode().detectsIssues()
                ? findingMerger.merge(ai.issues(), staticReport.findings(), request.mode())
                : List.of();

        Explanation explanation = new Explanation(
                ai.purpose(),
                ai.executionFlow().stream()
                        .map(step -> new Explanation.FlowStep(step.step(), step.description()))
                        .toList(),
                ai.components().stream()
                        .map(component -> new Explanation.Component(component.name(), component.description()))
                        .toList(),
                ai.overallRecommendations(),
                List.copyOf(warnings));

        // A "corrected" version identical to the input is not a suggestion.
        String corrected = request.mode().detectsIssues() ? ai.correctedSource() : null;
        if (corrected != null && corrected.strip().equals(source.strip())) {
            corrected = null;
        }
        // Keep the original's final newline so the comparison does not show a phantom change.
        if (corrected != null && source.endsWith("\n") && !corrected.endsWith("\n")) {
            corrected = corrected + "\n";
        }

        return new PipelineResult(
                ai.summary(),
                explanation,
                findings,
                corrected,
                outcome.provider(),
                outcome.model(),
                staticReport.toolsRun());
    }
}

package com.codelens.analysis;

import com.codelens.ai.LlmException;
import com.codelens.analysis.pipeline.AnalysisPipeline;
import com.codelens.analysis.pipeline.PipelineRequest;
import com.codelens.analysis.pipeline.PipelineResult;
import com.codelens.common.error.ApiException;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Executes one queued analysis on a worker thread and records the outcome. */
@Component
public class AnalysisRunner {

    private static final Logger log = LoggerFactory.getLogger(AnalysisRunner.class);
    private static final String GENERIC_FAILURE = "The analysis could not be completed. Please try again.";

    private final AnalysisStore store;
    private final AnalysisPipeline pipeline;

    public AnalysisRunner(AnalysisStore store, AnalysisPipeline pipeline) {
        this.store = store;
        this.pipeline = pipeline;
    }

    public void run(UUID analysisId) {
        try {
            Optional<PipelineRequest> request = store.begin(analysisId);
            if (request.isEmpty()) {
                return;
            }
            PipelineResult result = pipeline.run(request.get(), stage -> store.updateStage(analysisId, stage));
            store.complete(analysisId, result);
            log.info("Analysis {} completed with {} findings", analysisId, result.findings().size());
        } catch (LlmException ex) {
            log.warn("Analysis {} failed in the AI step: {} ({})", analysisId, ex.getMessage(), ex.kind());
            store.fail(analysisId, ex.userMessage());
        } catch (ApiException ex) {
            store.fail(analysisId, ex.getMessage());
        } catch (RuntimeException ex) {
            // Internal details stay in the log; the user sees a generic message.
            log.error("Analysis {} failed unexpectedly", analysisId, ex);
            store.fail(analysisId, GENERIC_FAILURE);
        }
    }
}

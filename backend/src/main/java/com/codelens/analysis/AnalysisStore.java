package com.codelens.analysis;

import com.codelens.analysis.dto.AnalysisDetailResponse;
import com.codelens.analysis.model.AnalysisDepth;
import com.codelens.analysis.model.AnalysisMode;
import com.codelens.analysis.model.AnalysisStage;
import com.codelens.analysis.model.AnalysisStatus;
import com.codelens.analysis.model.Language;
import com.codelens.analysis.persistence.Analysis;
import com.codelens.analysis.persistence.AnalysisIssue;
import com.codelens.analysis.persistence.AnalysisRepository;
import com.codelens.analysis.pipeline.Finding;
import com.codelens.analysis.pipeline.PipelineRequest;
import com.codelens.analysis.pipeline.PipelineResult;
import com.codelens.common.error.ApiException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * All database access for analyses, in short transactions. The pipeline runs
 * between these calls without holding a transaction or a connection, since a
 * model request can take a minute or more.
 */
@Service
public class AnalysisStore {

    private static final String INTERRUPTED_MESSAGE =
            "The analysis was interrupted by a server restart. Please run it again.";

    private final AnalysisRepository repository;
    private final AnalysisMapper mapper;
    private final Clock clock;

    public AnalysisStore(AnalysisRepository repository, AnalysisMapper mapper, Clock clock) {
        this.repository = repository;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional
    public AnalysisDetailResponse create(
            UUID userId, String title, Language language, AnalysisMode mode, AnalysisDepth depth, String source) {
        Analysis analysis = new Analysis(userId, title, language, mode, depth, source, clock.instant());
        return mapper.toDetail(repository.save(analysis));
    }

    /** Marks the analysis as running and returns what the pipeline needs, or empty if it was deleted. */
    @Transactional
    public Optional<PipelineRequest> begin(UUID id) {
        return repository.findById(id).map(analysis -> {
            analysis.setStatus(AnalysisStatus.RUNNING);
            analysis.setStage(AnalysisStage.VALIDATING);
            return new PipelineRequest(
                    analysis.getLanguage(), analysis.getMode(), analysis.getDepth(), analysis.getSourceCode());
        });
    }

    @Transactional
    public void updateStage(UUID id, AnalysisStage stage) {
        repository.findById(id).ifPresent(analysis -> analysis.setStage(stage));
    }

    @Transactional
    public void complete(UUID id, PipelineResult result) {
        repository.findById(id).ifPresent(analysis -> {
            analysis.setSummary(result.summary());
            analysis.setExplanation(mapper.writeExplanation(result.explanation()));
            analysis.setCorrectedCode(result.correctedCode());
            analysis.setLlmProvider(result.llmProvider());
            analysis.setLlmModel(truncate(result.llmModel(), 100));
            analysis.setStaticTools(truncate(String.join(",", result.staticTools()), 200));
            analysis.getIssues().clear();
            List<Finding> findings = result.findings();
            findings.forEach(finding -> analysis.addIssue(AnalysisIssue.from(finding)));
            analysis.setIssueCount(findings.size());
            analysis.setStatus(AnalysisStatus.COMPLETED);
            analysis.setStage(AnalysisStage.DONE);
            analysis.setErrorMessage(null);
            analysis.setCompletedAt(clock.instant());
        });
    }

    @Transactional
    public void fail(UUID id, String userMessage) {
        repository.findById(id).ifPresent(analysis -> {
            analysis.setStatus(AnalysisStatus.FAILED);
            analysis.setErrorMessage(truncate(userMessage, 500));
            analysis.setCompletedAt(clock.instant());
        });
    }

    /** Not found and not yours are deliberately the same answer. */
    @Transactional(readOnly = true)
    public AnalysisDetailResponse getOwned(UUID id, UUID userId) {
        return repository.findByIdAndUserId(id, userId)
                .map(mapper::toDetail)
                .orElseThrow(() -> ApiException.notFound("Analysis"));
    }

    @Transactional
    public void deleteOwned(UUID id, UUID userId) {
        // Loaded through the entity so the issues are removed with it.
        Analysis analysis = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Analysis"));
        repository.delete(analysis);
    }

    /** Analyses left unfinished by a previous process can never complete. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void failInterrupted() {
        repository.failUnfinished(
                List.of(AnalysisStatus.PENDING, AnalysisStatus.RUNNING),
                AnalysisStatus.FAILED,
                INTERRUPTED_MESSAGE,
                clock.instant());
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}

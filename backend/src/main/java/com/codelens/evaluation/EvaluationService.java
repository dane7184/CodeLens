package com.codelens.evaluation;

import com.codelens.ai.AiAnalyzer;
import com.codelens.auth.AuthenticatedUser;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.common.error.ApiException;
import com.codelens.common.ratelimit.RateLimiter;
import com.codelens.evaluation.dto.DatasetResponse;
import com.codelens.evaluation.dto.RunResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class EvaluationService {

    private final EvaluationStore store;
    private final EvaluationRunner runner;
    private final AiAnalyzer aiAnalyzer;
    private final RateLimiter rateLimiter;
    private final Executor executor;
    private final CodeLensProperties.RateLimit rateLimit;

    public EvaluationService(
            EvaluationStore store,
            EvaluationRunner runner,
            AiAnalyzer aiAnalyzer,
            RateLimiter rateLimiter,
            @Qualifier(EvaluationExecutorConfig.EVALUATION_EXECUTOR) Executor executor,
            CodeLensProperties properties) {
        this.store = store;
        this.runner = runner;
        this.aiAnalyzer = aiAnalyzer;
        this.rateLimiter = rateLimiter;
        this.executor = executor;
        this.rateLimit = properties.evaluation().rateLimit();
    }

    public List<DatasetResponse> datasets() {
        return store.datasets().stream().map(DatasetResponse::from).toList();
    }

    /**
     * Starts a run in the background and returns it immediately. A run makes
     * one model request per case, so starting one is rate limited and only one
     * can be in progress at a time.
     */
    public RunResponse start(AuthenticatedUser user) {
        rateLimiter.acquire("evaluation:" + user.id(), rateLimit.maxRequests(), rateLimit.window(),
                "You have started several evaluation runs recently. Please wait before starting another.");
        RunResponse run = store.start(user.id(), aiAnalyzer.provider().name(), aiAnalyzer.provider().model());
        try {
            executor.execute(() -> runner.run(run.id()));
        } catch (RejectedExecutionException ex) {
            store.fail(run.id(), "The service is busy.");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_BUSY",
                    "The service is busy. Please try again in a moment.");
        }
        return run;
    }

    public List<RunResponse> runs() {
        return store.recentRuns();
    }

    public RunResponse run(UUID id) {
        return store.run(id);
    }
}

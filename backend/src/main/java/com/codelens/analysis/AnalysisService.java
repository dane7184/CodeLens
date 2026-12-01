package com.codelens.analysis;

import com.codelens.analysis.dto.AnalysisDetailResponse;
import com.codelens.analysis.dto.CreateAnalysisRequest;
import com.codelens.analysis.pipeline.SourceValidator;
import com.codelens.auth.AuthenticatedUser;
import com.codelens.common.config.CodeLensProperties;
import com.codelens.common.error.ApiException;
import com.codelens.common.ratelimit.RateLimiter;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AnalysisService {

    private final AnalysisStore store;
    private final AnalysisRunner runner;
    private final SourceValidator sourceValidator;
    private final RateLimiter rateLimiter;
    private final Executor executor;
    private final CodeLensProperties.RateLimit rateLimit;

    public AnalysisService(
            AnalysisStore store,
            AnalysisRunner runner,
            SourceValidator sourceValidator,
            RateLimiter rateLimiter,
            @Qualifier(AnalysisExecutorConfig.ANALYSIS_EXECUTOR) Executor executor,
            CodeLensProperties properties) {
        this.store = store;
        this.runner = runner;
        this.sourceValidator = sourceValidator;
        this.rateLimiter = rateLimiter;
        this.executor = executor;
        this.rateLimit = properties.analysis().rateLimit();
    }

    /**
     * Validates and stores the submission, then queues it. The caller gets the
     * pending analysis back immediately and polls for the result.
     */
    public AnalysisDetailResponse submit(AuthenticatedUser user, CreateAnalysisRequest request) {
        // Reject bad input before it counts against the user's quota.
        String source = sourceValidator.validate(request.sourceCode());
        rateLimiter.acquire("analysis:" + user.id(), rateLimit.maxRequests(), rateLimit.window(),
                "You have reached the analysis limit. Please wait before submitting more code.");

        AnalysisDetailResponse created = store.create(
                user.id(), title(request.title(), source), request.language(), request.mode(),
                request.depthOrDefault(), source);
        try {
            executor.execute(() -> runner.run(created.id()));
        } catch (RejectedExecutionException ex) {
            store.fail(created.id(), "The service is busy. Please try again in a moment.");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_BUSY",
                    "The service is busy. Please try again in a moment.");
        }
        return created;
    }

    public AnalysisDetailResponse get(AuthenticatedUser user, UUID id) {
        return store.getOwned(id, user.id());
    }

    public void delete(AuthenticatedUser user, UUID id) {
        store.deleteOwned(id, user.id());
    }

    /** The given title (usually a file name), or the first meaningful line of the code. */
    static String title(String requested, String source) {
        if (requested != null && !requested.isBlank()) {
            return abbreviate(requested.strip(), 120);
        }
        return source.lines()
                .map(String::strip)
                .filter(line -> line.length() > 2)
                .findFirst()
                .map(line -> abbreviate(line, 80))
                .orElse("Untitled analysis");
    }

    private static String abbreviate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}

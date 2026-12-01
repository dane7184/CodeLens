package com.codelens.common.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed view of everything under the {@code codelens} configuration prefix.
 * Defaults live in application.yml.
 */
@ConfigurationProperties(prefix = "codelens")
public record CodeLensProperties(
        Security security,
        Analysis analysis,
        Llm llm,
        StaticAnalysis staticAnalysis,
        Evaluation evaluation) {

    public record Security(Jwt jwt, RefreshCookie refreshCookie, Cors cors, RateLimit loginRateLimit) {
    }

    public record Jwt(String secret, Duration accessTokenTtl, Duration refreshTokenTtl) {
    }

    public record RefreshCookie(boolean secure, String sameSite) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record RateLimit(int maxRequests, Duration window) {
    }

    public record Analysis(
            int maxSourceChars,
            int maxSourceLines,
            int workerThreads,
            int queueCapacity,
            RateLimit rateLimit) {
    }

    public record Llm(
            String provider,
            String apiKey,
            String baseUrl,
            String model,
            double temperature,
            int maxTokens,
            Duration timeout,
            Duration connectTimeout,
            int maxRetries,
            Duration retryBackoff,
            boolean refusalFallback) {
    }

    public record StaticAnalysis(
            boolean enabled,
            Duration timeout,
            int maxFindings,
            Semgrep semgrep,
            Eslint eslint) {
    }

    public record Semgrep(boolean enabled, String command, List<String> extraConfigs) {
    }

    public record Eslint(boolean enabled, String nodeCommand, String directory) {
    }

    public record Evaluation(boolean validateFixes, RateLimit rateLimit) {
    }
}

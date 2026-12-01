package com.codelens.analysis;

import com.codelens.common.config.CodeLensProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class AnalysisExecutorConfig {

    public static final String ANALYSIS_EXECUTOR = "analysisExecutor";

    /**
     * Bounded pool for analyses. When every worker is busy and the queue is
     * full, new submissions are rejected with 503 instead of piling up.
     */
    @Bean(ANALYSIS_EXECUTOR)
    public ThreadPoolTaskExecutor analysisExecutor(CodeLensProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.analysis().workerThreads());
        executor.setMaxPoolSize(properties.analysis().workerThreads());
        executor.setQueueCapacity(properties.analysis().queueCapacity());
        executor.setThreadNamePrefix("analysis-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        return executor;
    }
}

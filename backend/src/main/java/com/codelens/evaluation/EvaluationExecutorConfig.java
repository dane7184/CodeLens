package com.codelens.evaluation;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class EvaluationExecutorConfig {

    public static final String EVALUATION_EXECUTOR = "evaluationExecutor";

    /** A single worker: evaluation runs execute one at a time and never compete with user analyses. */
    @Bean(EVALUATION_EXECUTOR)
    public ThreadPoolTaskExecutor evaluationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.setThreadNamePrefix("evaluation-");
        return executor;
    }
}

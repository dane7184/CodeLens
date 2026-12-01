package com.codelens.ai.provider;

import com.codelens.ai.LlmProvider;
import com.codelens.common.config.CodeLensProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses the {@link LlmProvider} from configuration. This is the only place that knows the concrete classes. */
@Configuration
public class LlmProviderConfig {

    private static final Logger log = LoggerFactory.getLogger(LlmProviderConfig.class);

    @Bean
    @ConditionalOnMissingBean(LlmProvider.class)
    public LlmProvider llmProvider(CodeLensProperties properties, ObjectMapper objectMapper) {
        CodeLensProperties.Llm settings = properties.llm();
        String configured = settings.provider() == null ? "" : settings.provider().trim().toLowerCase(Locale.ROOT);

        LlmProvider provider = switch (configured) {
            case AnthropicLlmProvider.NAME -> new AnthropicLlmProvider(settings);
            case OpenAiCompatibleLlmProvider.NAME, "openai" -> new OpenAiCompatibleLlmProvider(settings);
            case "", DemoLlmProvider.NAME -> new DemoLlmProvider(objectMapper);
            default -> throw new IllegalStateException(
                    "Unknown LLM_PROVIDER '%s'. Use anthropic, openai-compatible or demo.".formatted(configured));
        };

        if (provider.isDemo()) {
            log.warn("No LLM provider is configured: using the built-in demo analyzer (pattern rules, not a model). "
                    + "Set LLM_PROVIDER and LLM_API_KEY for real analysis.");
        } else {
            log.info("LLM provider: {} (model {})", provider.name(), provider.model());
        }
        return provider;
    }
}

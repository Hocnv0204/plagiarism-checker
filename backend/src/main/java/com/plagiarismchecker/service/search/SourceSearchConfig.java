package com.plagiarismchecker.service.search;

import com.plagiarismchecker.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Picks the web search provider from {@code app.web-search.provider}. */
@Configuration
public class SourceSearchConfig {

    @Bean
    public SourceSearch sourceSearch(AppProperties properties) {
        AppProperties.WebSearch w = properties.webSearch();
        return switch (w.provider()) {
            case "none" -> new NoOpSourceSearch();
            case "anthropic" -> new AnthropicWebSearchSourceSearch(w.anthropic().apiKey(), w.anthropic().baseUrl(),
                    w.anthropic().model());
            case "brave" -> new BraveSourceSearch(w.brave().apiKey(), w.brave().baseUrl(), w.resultsPerQuery(),
                    w.brave().delayMs());
            default -> throw new IllegalStateException("Unknown APP_WEB_SEARCH_PROVIDER '" + w.provider()
                    + "'. Use none, anthropic or brave.");
        };
    }
}

package com.plagiarismchecker.service.search;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaWebSearchResultBlock;
import com.anthropic.models.beta.messages.BetaWebSearchTool20260318;
import com.anthropic.models.beta.messages.MessageCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds candidate sources with the Anthropic Messages API and its server-side web_search tool. Claude
 * runs one search per rare sentence; the URLs and titles of the search results are collected from the
 * web_search_tool_result blocks. Claude's own text is not used.
 *
 * <p>Server-side refusal fallbacks are on ({@code fallbacks: "default"}), so a request the model
 * declines is retried on a fallback model instead of stopping.</p>
 */
public class AnthropicWebSearchSourceSearch implements SourceSearch {

    private static final Logger log = LoggerFactory.getLogger(AnthropicWebSearchSourceSearch.class);
    private static final int MAX_CONTINUATIONS = 3;

    private final AnthropicClient client;
    private final String model;

    /**
     * With {@code apiKey} set, that key is used. Without one, the SDK looks for credentials itself
     * (ANTHROPIC_API_KEY, ANTHROPIC_AUTH_TOKEN, or a profile saved by {@code ant auth login}).
     */
    public AnthropicWebSearchSourceSearch(String apiKey, String baseUrl, String model) {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder();
        if (apiKey == null || apiKey.isBlank()) {
            log.info("No ANTHROPIC_API_KEY set; using the Anthropic SDK's own credential lookup (e.g. ant auth login).");
            builder.fromEnv();
        } else {
            builder.apiKey(apiKey);
        }
        this.client = builder.baseUrl(baseUrl).build();
        this.model = model;
    }

    @Override
    public String name() {
        return "anthropic";
    }

    static String prompt(List<String> queries) {
        StringBuilder sb = new StringBuilder("""
                Search the web for pages that may contain the sentences below, or close rewordings of them.
                They come from a student essay that is being checked for plagiarism. Run one web search per
                sentence, using its most distinctive words. Do not summarise or comment; only the search
                results are used.

                """);
        for (int i = 0; i < queries.size(); i++) {
            sb.append(i + 1).append(". ").append(queries.get(i).replaceAll("\\s+", " ").strip()).append('\n');
        }
        return sb.toString();
    }

    @Override
    public List<SearchResult> search(List<String> queries) {
        Map<String, SearchResult> results = new LinkedHashMap<>();
        if (queries.isEmpty()) {
            return List.of();
        }
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(16_000L)
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                .addTool(BetaWebSearchTool20260318.builder().maxUses((long) queries.size()).build())
                .addUserMessage(prompt(queries));
        for (int round = 0; round <= MAX_CONTINUATIONS; round++) {
            BetaMessage message = client.beta().messages().create(params.build());
            collect(message.content(), results);
            BetaStopReason stop = message.stopReason().orElse(null);
            if (BetaStopReason.REFUSAL.equals(stop)) {
                log.warn("The web search request was declined; {} results collected.", results.size());
            }
            if (!BetaStopReason.PAUSE_TURN.equals(stop)) {
                break;
            }
            // A long server-tool turn was paused: send it back unchanged so the model can continue.
            params.addMessage(message);
        }
        return new ArrayList<>(results.values());
    }

    static void collect(List<BetaContentBlock> content, Map<String, SearchResult> results) {
        for (BetaContentBlock block : content) {
            block.webSearchToolResult().ifPresent(r -> {
                if (r.content().isError()) {
                    log.warn("A web search failed: {}", r.content().error().map(Object::toString).orElse("unknown error"));
                    return;
                }
                for (BetaWebSearchResultBlock result : r.content().resultBlocks().orElse(List.of())) {
                    results.putIfAbsent(result.url(), new SearchResult(result.url(), result.title()));
                }
            });
        }
    }
}

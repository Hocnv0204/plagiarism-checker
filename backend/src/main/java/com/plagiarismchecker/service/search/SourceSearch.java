package com.plagiarismchecker.service.search;

import java.util.List;

/**
 * Step 7: look for sources on the web. Chosen with {@code app.web-search.provider}:
 * {@code none}, {@code anthropic} (the Anthropic API's web_search tool) or {@code brave}
 * (Brave Search API). Pages are fetched and checked by {@link WebSourceDiscovery}.
 */
public interface SourceSearch {

    record SearchResult(String url, String title) {
    }

    String name();

    default boolean enabled() {
        return true;
    }

    /** @param queries the rarest sentences of the document, 10 to 20 of them */
    List<SearchResult> search(List<String> queries);
}

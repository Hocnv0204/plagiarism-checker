package com.plagiarismchecker.service;

import java.util.List;

/**
 * Step 7 (phase 3): look for sources on the web. Planned implementations, chosen with
 * {@code app.web-search.provider}:
 * <ul>
 *   <li>{@code anthropic}: the Anthropic API with the web_search tool, given the document's rarest sentences;</li>
 *   <li>{@code brave}: a search API (e.g. Brave Search) with quoted queries.</li>
 * </ul>
 * Both need an API key (set it in .env, never in the repository) and cost money per call. Fetched
 * pages are then run through steps 2 to 6 and stored in the corpus so they are not fetched twice.
 */
public interface SourceSearch {

    record WebSource(String url, String title, String text) {
    }

    /** @param queries the 10 to 20 rarest sentences of the document */
    List<WebSource> search(List<String> queries);
}

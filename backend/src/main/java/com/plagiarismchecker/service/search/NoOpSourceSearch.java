package com.plagiarismchecker.service.search;

import java.util.List;

/** Web search is off ({@code app.web-search.provider=none}). */
public class NoOpSourceSearch implements SourceSearch {

    @Override
    public String name() {
        return "none";
    }

    @Override
    public boolean enabled() {
        return false;
    }

    @Override
    public List<SearchResult> search(List<String> queries) {
        return List.of();
    }
}

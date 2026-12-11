package com.plagiarismchecker.service.search;

import com.plagiarismchecker.service.search.FixtureServer.Response;
import com.plagiarismchecker.service.search.SourceSearch.SearchResult;
import org.junit.jupiter.api.Test;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Runs against a local server that returns a hand-written response in the shape of Brave's web
 * search API. This checks the request we send and how we read the answer, not the live service.
 */
class BraveSourceSearchTest {

    static final String FIXTURE = """
            {"type":"search","query":{"original":"x"},
             "web":{"type":"search","results":[
               {"title":"Public transport and cities","url":"https://example.org/transport","description":"..."},
               {"title":"Duplicate","url":"https://example.org/shared","description":"..."}]}}
            """;
    static final String FIXTURE_2 = """
            {"web":{"results":[{"title":"Shared page","url":"https://example.org/shared"},
                               {"title":"Other","url":"https://example.net/other"}]}}
            """;

    @Test
    void sendsQuotedQueryWithKeyAndCollectsUniqueResults() throws Exception {
        try (FixtureServer server = new FixtureServer(r -> r.query().contains("second") ? Response.json(FIXTURE_2)
                : r.query().contains("broken") ? Response.of(500, "text/plain", "oops") : Response.json(FIXTURE))) {
            BraveSourceSearch search = new BraveSourceSearch("test-key", server.baseUrl(), 3, 0);
            List<SearchResult> results = search.search(List.of(
                    "Governments should invest in \"public\" transport rather than roads",
                    "broken query",
                    "second query about roads"));

            assertThat(results).extracting(SearchResult::url).containsExactly(
                    "https://example.org/transport", "https://example.org/shared", "https://example.net/other");
            assertThat(server.requests).hasSize(3);
            FixtureServer.Request first = server.requests.get(0);
            assertThat(first.path()).isEqualTo("/res/v1/web/search");
            assertThat(first.headers().getFirst("X-Subscription-Token")).isEqualTo("test-key");
            String q = URLDecoder.decode(first.query(), StandardCharsets.UTF_8);
            assertThat(q).contains("count=3")
                    .contains("q=\"Governments should invest in public transport rather than roads\"");
        }
    }

    @Test
    void refusesToStartWithoutAKey() {
        assertThatThrownBy(() -> new BraveSourceSearch(" ", "http://localhost", 3, 0))
                .hasMessageContaining("BRAVE_SEARCH_API_KEY");
    }
}

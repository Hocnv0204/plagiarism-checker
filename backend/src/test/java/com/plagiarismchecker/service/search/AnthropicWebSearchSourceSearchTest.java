package com.plagiarismchecker.service.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.plagiarismchecker.service.search.FixtureServer.Response;
import com.plagiarismchecker.service.search.SourceSearch.SearchResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the official Anthropic Java SDK against a local server that returns hand-written Messages API
 * responses (not recordings of the live API). It checks the request we build (model, web search tool,
 * server-side fallbacks) and how results, a paused turn, an error and a refusal are handled.
 */
class AnthropicWebSearchSourceSearchTest {

    private static String message(String stopReason, String content) {
        return """
                {"id":"msg_test","type":"message","role":"assistant","model":"claude-opus-5-5",
                 "content":[%s],"stop_reason":"%s","stop_sequence":null,
                 "usage":{"input_tokens":12,"output_tokens":7}}
                """.formatted(content, stopReason);
    }

    private static String searchResult(String id, String... urls) {
        StringBuilder b = new StringBuilder();
        for (String u : urls) {
            if (!b.isEmpty()) {
                b.append(',');
            }
            b.append("""
                    {"type":"web_search_result","url":"%s","title":"Title of %s","encrypted_content":"e","page_age":null}
                    """.formatted(u, u));
        }
        return """
                {"type":"server_tool_use","id":"%s","name":"web_search","input":{"query":"q"}},
                {"type":"web_search_tool_result","tool_use_id":"%s","content":[%s]}
                """.formatted(id, id, b);
    }

    @Test
    void buildsTheRequestAndCollectsResultsAcrossAPausedTurn() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        String first = message("pause_turn", searchResult("srvtoolu_1", "https://a.example/one", "https://b.example/two"));
        String second = message("end_turn", searchResult("srvtoolu_2", "https://b.example/two", "https://c.example/three")
                + """
                , {"type":"web_search_tool_result","tool_use_id":"srvtoolu_3",
                   "content":{"type":"web_search_tool_result_error","error_code":"max_uses_exceeded"}},
                  {"type":"text","text":"Done."}
                """);
        try (FixtureServer server = new FixtureServer(r -> Response.json(calls.getAndIncrement() == 0 ? first : second))) {
            AnthropicWebSearchSourceSearch search = new AnthropicWebSearchSourceSearch("test-key-not-real", server.baseUrl(),
                    "claude-opus-5-5");
            List<SearchResult> results = search.search(List.of("Sentence one from the essay.", "Sentence two."));

            assertThat(results).extracting(SearchResult::url)
                    .containsExactly("https://a.example/one", "https://b.example/two", "https://c.example/three");
            assertThat(server.requests).hasSize(2);

            FixtureServer.Request req = server.requests.get(0);
            assertThat(req.path()).isEqualTo("/v1/messages");
            // SDK 3.x sends the key as a bearer token.
            assertThat(req.headers().getFirst("Authorization")).isEqualTo("Bearer test-key-not-real");
            assertThat(req.headers().getFirst("anthropic-beta")).contains("server-side-fallback-2026-07-01");
            JsonNode body = new ObjectMapper().readTree(req.body());
            assertThat(body.path("model").asText()).isEqualTo("claude-opus-5-5");
            assertThat(body.path("fallbacks").asText()).isEqualTo("default");
            assertThat(body.path("tools").get(0).path("type").asText()).isEqualTo("web_search_20260318");
            assertThat(body.path("tools").get(0).path("max_uses").asInt()).isEqualTo(2);
            assertThat(body.path("messages").get(0).path("content").asText()).contains("1. Sentence one from the essay.");

            // The paused assistant turn is sent back unchanged so the model can continue.
            JsonNode resend = new ObjectMapper().readTree(server.requests.get(1).body()).path("messages");
            assertThat(resend).hasSize(2);
            assertThat(resend.get(1).path("role").asText()).isEqualTo("assistant");
        }
    }

    @Test
    void aRefusalKeepsWhateverWasFound() throws Exception {
        String refused = message("refusal", searchResult("srvtoolu_1", "https://a.example/one"));
        try (FixtureServer server = new FixtureServer(r -> Response.json(refused))) {
            List<SearchResult> results = new AnthropicWebSearchSourceSearch("k", server.baseUrl(), "claude-opus-5-5")
                    .search(List.of("A sentence."));
            assertThat(results).extracting(SearchResult::url).containsExactly("https://a.example/one");
            assertThat(server.requests).hasSize(1);
        }
    }

}

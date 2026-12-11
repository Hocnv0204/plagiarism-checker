package com.plagiarismchecker.service.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Brave Search API (https://api.search.brave.com/res/v1/web/search). Each query is sent as a quoted
 * phrase of at most 25 words. The free plan allows about one request per second, so requests are
 * spaced by {@code delayMs}.
 */
public class BraveSourceSearch implements SourceSearch {

    private static final Logger log = LoggerFactory.getLogger(BraveSourceSearch.class);
    private static final int MAX_QUERY_WORDS = 25;

    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();
    private final String apiKey;
    private final String baseUrl;
    private final int resultsPerQuery;
    private final long delayMs;

    public BraveSourceSearch(String apiKey, String baseUrl, int resultsPerQuery, long delayMs) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("APP_WEB_SEARCH_PROVIDER=brave needs BRAVE_SEARCH_API_KEY in the environment.");
        }
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.resultsPerQuery = resultsPerQuery;
        this.delayMs = delayMs;
        this.http = HttpClient.newBuilder().proxy(ProxySelector.getDefault())
                .connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String name() {
        return "brave";
    }

    @Override
    public List<SearchResult> search(List<String> queries) {
        Map<String, SearchResult> results = new LinkedHashMap<>();
        for (int i = 0; i < queries.size(); i++) {
            if (i > 0 && delayMs > 0) {
                sleep(delayMs);
            }
            String q = "\"" + String.join(" ", Arrays.stream(queries.get(i).replace("\"", " ").strip().split("\\s+"))
                    .limit(MAX_QUERY_WORDS).toList()) + "\"";
            URI uri = URI.create(baseUrl + "/res/v1/web/search?count=" + resultsPerQuery + "&q="
                    + URLEncoder.encode(q, StandardCharsets.UTF_8));
            HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                    .header("Accept", "application/json")
                    .header("X-Subscription-Token", apiKey)
                    .GET().build();
            try {
                HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    log.warn("Brave Search returned HTTP {} for query {}", response.statusCode(), i + 1);
                    continue;
                }
                for (JsonNode r : json.readTree(response.body()).path("web").path("results")) {
                    String url = r.path("url").asText(null);
                    if (url != null && !results.containsKey(url)) {
                        results.put(url, new SearchResult(url, r.path("title").asText(url)));
                    }
                }
            } catch (IOException e) {
                log.warn("Brave Search request {} failed: {}", i + 1, e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return new ArrayList<>(results.values());
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

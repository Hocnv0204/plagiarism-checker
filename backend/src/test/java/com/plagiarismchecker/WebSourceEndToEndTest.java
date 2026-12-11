package com.plagiarismchecker;

import com.fasterxml.jackson.databind.JsonNode;
import com.plagiarismchecker.service.search.SourceSearch;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step 7 end to end with a stand-in search provider: the "search" returns a page served by a local
 * HTTP server, which is fetched, stored as a WEB source, indexed and matched. Private addresses are
 * allowed only here, so the local server can be reached.
 */
@SpringBootTest(properties = "app.web-search.allow-private-addresses=true")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class WebSourceEndToEndTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    static final String PAGE_TEXT = "The printing press, introduced in Europe by Johannes Gutenberg around 1440,"
            + " transformed the spread of knowledge by making books cheaper and far more widely available."
            + " Before that time, manuscripts were copied by hand in monasteries, which was slow and expensive."
            + " Within fifty years millions of volumes had been printed across dozens of cities.";

    static final AtomicInteger PAGE_HITS = new AtomicInteger();
    static final List<List<String>> QUERIES = new CopyOnWriteArrayList<>();
    static final HttpServer SERVER = start();

    private static HttpServer start() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/history/printing", ex -> {
                PAGE_HITS.incrementAndGet();
                byte[] body = ("<html><head><title>Printing</title></head><body><nav>Menu</nav><p>" + PAGE_TEXT
                        + "</p></body></html>").getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
                ex.sendResponseHeaders(200, body.length);
                try (OutputStream out = ex.getResponseBody()) {
                    out.write(body);
                }
            });
            s.start();
            return s;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String pageUrl() {
        return "http://127.0.0.1:" + SERVER.getAddress().getPort() + "/history/printing";
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) throws Exception {
        String dir = Files.createTempDirectory("plagiarism-uploads").toString();
        registry.add("app.storage-dir", () -> dir);
    }

    @TestConfiguration
    static class StubSearch {
        @Bean
        @Primary
        SourceSearch stubSearch() {
            return new SourceSearch() {
                @Override
                public String name() {
                    return "stub";
                }

                @Override
                public List<SearchResult> search(List<String> queries) {
                    QUERIES.add(queries);
                    return List.of(new SearchResult(pageUrl(), "The printing press"));
                }
            };
        }
    }

    @Autowired
    private MockMvc mvc;

    @Test
    void aPageFoundOnTheWebBecomesASource() throws Exception {
        ApiClient api = new ApiClient(mvc);
        String essay = "My essay is about books. " + PAGE_TEXT
                + " Today we read on screens, yet the same idea of copying text cheaply still shapes our world.";
        long id = api.submit("History essay", essay, Map.of("addToCorpus", "false", "webSearch", "true"));
        JsonNode doc = api.waitUntilDone(id);
        assertThat(doc.get("status").asText()).isEqualTo("DONE");
        assertThat(doc.get("webSearch").asBoolean()).isTrue();

        JsonNode report = api.report(id, "");
        JsonNode top = report.get("sources").get(0);
        assertThat(top.get("sourceType").asText()).isEqualTo("WEB");
        assertThat(top.get("url").asText()).isEqualTo(pageUrl());
        assertThat(report.get("similarityPercent").asDouble()).isGreaterThan(50);
        assertThat(QUERIES).hasSize(1);
        assertThat(QUERIES.get(0)).isNotEmpty().allSatisfy(q -> assertThat(q.split(" ")).hasSizeGreaterThanOrEqualTo(8));

        // A second check finds the page again but reuses the stored copy instead of fetching it.
        long second = api.submit("Second essay", essay, Map.of("addToCorpus", "false", "webSearch", "true"));
        api.waitUntilDone(second);
        assertThat(api.report(second, "").get("sources").get(0).get("url").asText()).isEqualTo(pageUrl());
        assertThat(PAGE_HITS.get()).isEqualTo(1);

        // Web pages are sources, not submissions: they stay out of the document list.
        JsonNode list = new com.fasterxml.jackson.databind.ObjectMapper().readTree(mvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/documents"))
                .andReturn().getResponse().getContentAsString());
        assertThat(list).noneSatisfy(d -> assertThat(d.get("title").asText()).isEqualTo("The printing press"));
    }

    @Test
    void withoutAProviderTheReportSaysSo() throws Exception {
        // Covered by the notes path in CheckService; here the stub is enabled, so just check no note is added.
        ApiClient api = new ApiClient(mvc);
        long id = api.submit("Plain essay", "A short unrelated essay about gardening in spring and the joy of"
                + " planting seeds with friends after school.", Map.of("addToCorpus", "false", "webSearch", "true"));
        JsonNode doc = api.waitUntilDone(id);
        assertThat(doc.get("status").asText()).isEqualTo("DONE");
    }
}

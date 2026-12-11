package com.plagiarismchecker;

import com.fasterxml.jackson.databind.JsonNode;
import com.plagiarismchecker.service.paraphrase.EmbeddingClient;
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

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Paraphrase layer end to end: sentence vectors go into pgvector (HNSW index), nearest neighbours come
 * back and the report labels them PARAPHRASE. The embedding model is replaced by
 * {@link HashingEmbeddingClient}, so this tests the plumbing and rules, not bge-base itself.
 */
@SpringBootTest(properties = "app.paraphrase.enabled=true")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class ParaphraseEndToEndTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) throws Exception {
        registry.add("app.storage-dir", () -> tempDir());
    }

    private static String tempDir() {
        try {
            return Files.createTempDirectory("plagiarism-uploads").toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @TestConfiguration
    static class FakeModel {
        @Bean
        @Primary
        EmbeddingClient hashingEmbeddings() {
            return new HashingEmbeddingClient();
        }
    }

    static final List<String> SOURCE_SENTENCES = List.of(
            "Public transport systems reduce congestion and pollution in crowded modern cities every single day",
            "Governments that fund buses and trains see fewer private cars on their busiest roads during rush hour",
            "Cheap and reliable service persuades commuters to leave their vehicles at home and travel together",
            "Cycling lanes also help because short journeys become faster and safer for ordinary residents");

    /** Same words, each sentence written backwards: no 8-word run is shared, so only embeddings can see it. */
    static String reworded(List<String> sentences) {
        return sentences.stream().map(s -> {
            List<String> w = new ArrayList<>(Arrays.asList(s.split(" ")));
            Collections.reverse(w);
            return w.get(0).substring(0, 1).toUpperCase() + String.join(" ", w).substring(1);
        }).collect(Collectors.joining(". ", "", "."));
    }

    @Autowired
    private MockMvc mvc;

    @Test
    void rewordedSentencesAreReportedAsParaphrase() throws Exception {
        ApiClient api = new ApiClient(mvc);
        long source = api.submit("Transport article", String.join(". ", SOURCE_SENTENCES) + ".",
                Map.of("check", "false"));
        assertThat(api.waitUntilDone(source).get("status").asText()).isEqualTo("DONE");

        String essay = reworded(SOURCE_SENTENCES) + " My grandmother grew tomatoes behind the old stone house in"
                + " the village where we spent every long summer holiday together.";
        long id = api.submit("Student essay", essay, Map.of("addToCorpus", "false"));
        JsonNode doc = api.waitUntilDone(id);
        assertThat(doc.get("status").asText()).isEqualTo("DONE");
        assertThat(doc.get("errorMessage").isNull()).isTrue();

        JsonNode report = api.report(id, "?minWords=0");
        assertThat(report.get("verbatimPercent").asDouble()).isZero();
        assertThat(report.get("paraphrasePercent").asDouble()).isGreaterThan(60);
        assertThat(report.get("paraphrasePercent").asDouble()).isLessThan(100);
        assertThat(report.get("sources").get(0).get("documentId").asLong()).isEqualTo(source);
        assertThat(report.get("passages")).allSatisfy(p -> assertThat(p.get("type").asText()).isEqualTo("PARAPHRASE"));

        mvc.perform(get("/api/documents/" + id + "/report.pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("similarity-report-" + id + ".pdf")));
    }

    @Test
    void verbatimCopyIsNotCountedTwice() throws Exception {
        ApiClient api = new ApiClient(mvc);
        String text = "Renewable energy from wind and sunlight can power entire regions without burning coal or gas."
                + " Storage batteries smooth out the gaps when the weather does not cooperate with demand.";
        long source = api.submit("Energy source", text, Map.of("check", "false"));
        api.waitUntilDone(source);
        long id = api.submit("Copied essay", text, Map.of("addToCorpus", "false"));
        api.waitUntilDone(id);
        JsonNode report = api.report(id, "");
        assertThat(report.get("verbatimPercent").asDouble()).isEqualTo(100.0);
        assertThat(report.get("paraphrasePercent").asDouble()).isZero();
    }

    @Test
    void promptWordsCanBeLeftOut() throws Exception {
        ApiClient api = new ApiClient(mvc);
        String prompt = "Some people believe that university education should be free for every student who wants it."
                + " Discuss both views and give your own opinion.";
        String essay = "Some people believe that university education should be free for every student who wants it."
                + " I partly agree, because talented learners from poor families would otherwise never enrol at all.";
        long id = api.submit("Essay with prompt", essay, Map.of("addToCorpus", "false", "prompt", prompt));
        api.waitUntilDone(id);
        JsonNode with = api.report(id, "?excludePrompt=true");
        JsonNode without = api.report(id, "?excludePrompt=false");
        assertThat(with.get("hasPrompt").asBoolean()).isTrue();
        assertThat(with.get("countedWords").asInt()).isLessThan(without.get("countedWords").asInt());
        assertThat(without.get("countedWords").asInt() - with.get("countedWords").asInt()).isGreaterThanOrEqualTo(15);
    }
}

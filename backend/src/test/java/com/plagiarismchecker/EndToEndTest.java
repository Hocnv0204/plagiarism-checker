package com.plagiarismchecker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Upload → extract → fingerprint → match → report, against a real PostgreSQL (pgvector image) in
 * Docker. Skipped automatically when Docker is not available.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class EndToEndTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) throws Exception {
        Path dir = Files.createTempDirectory("plagiarism-uploads");
        registry.add("app.storage-dir", dir::toString);
    }

    private static final Path SAMPLES = Path.of("..", "samples");

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper json = new ObjectMapper();

    private long upload(Path file, boolean check, boolean addToCorpus) throws Exception {
        MockMultipartFile part = new MockMultipartFile("file", file.getFileName().toString(), "text/plain",
                Files.readAllBytes(file));
        String body = mvc.perform(multipart("/api/documents").file(part)
                        .param("check", String.valueOf(check))
                        .param("addToCorpus", String.valueOf(addToCorpus)))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private JsonNode waitUntilDone(long id) throws Exception {
        for (int i = 0; i < 200; i++) {
            JsonNode doc = json.readTree(mvc.perform(get("/api/documents/" + id))
                    .andReturn().getResponse().getContentAsString());
            String s = doc.get("status").asText();
            if (s.equals("DONE") || s.equals("FAILED")) {
                return doc;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Document " + id + " did not finish");
    }

    private JsonNode report(long id, String query) throws Exception {
        return json.readTree(mvc.perform(get("/api/documents/" + id + "/report" + query))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void detectsCopiedPassagesFromTheCorpus() throws Exception {
        long energy = upload(SAMPLES.resolve("corpus/renewable-energy.txt"), false, true);
        long social = upload(SAMPLES.resolve("corpus/social-media-teenagers.txt"), false, true);
        long remote = upload(SAMPLES.resolve("corpus/remote-work.txt"), false, true);
        for (long id : new long[]{energy, social, remote}) {
            assertThat(waitUntilDone(id).get("status").asText()).isEqualTo("DONE");
        }

        long copied = upload(SAMPLES.resolve("submissions/student-essay-copied.txt"), true, true);
        assertThat(waitUntilDone(copied).get("status").asText()).isEqualTo("DONE");
        JsonNode r = report(copied, "");

        double similarity = r.get("similarityPercent").asDouble();
        assertThat(similarity).isBetween(40.0, 80.0);
        assertThat(r.get("sources")).hasSize(2);
        assertThat(r.get("sources").get(0).get("documentId").asLong()).isEqualTo(energy);
        assertThat(r.get("sources").get(1).get("documentId").asLong()).isEqualTo(social);
        double sum = r.get("sources").get(0).get("percent").asDouble() + r.get("sources").get(1).get("percent").asDouble();
        assertThat(sum).isCloseTo(similarity, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(r.get("highlights").size()).isPositive();
        assertThat(r.get("passages").get(0).get("sourceExcerpt").asText()).isNotBlank();

        // Excluding references cannot raise the score; a high minimum length lowers it.
        assertThat(report(copied, "?excludeReferences=true").get("similarityPercent").asDouble())
                .isGreaterThanOrEqualTo(similarity);
        assertThat(report(copied, "?minWords=40").get("similarityPercent").asDouble()).isLessThan(similarity);

        long original = upload(SAMPLES.resolve("submissions/student-essay-original.txt"), true, false);
        assertThat(waitUntilDone(original).get("status").asText()).isEqualTo("DONE");
        assertThat(report(original, "").get("similarityPercent").asDouble()).isZero();
    }

    @Test
    void pastedTextIsCheckedToo() throws Exception {
        String text = "Few technologies have changed the daily lives of young people as quickly as social media, "
                + "and most teenagers now carry a smartphone and check several apps many times each day.";
        String body = mvc.perform(multipart("/api/documents").param("text", text).param("addToCorpus", "false"))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(body).get("id").asLong();
        assertThat(waitUntilDone(id).get("status").asText()).isEqualTo("DONE");
    }

    @Test
    void rejectsEmptyUpload() throws Exception {
        mvc.perform(multipart("/api/documents")).andExpect(status().isBadRequest());
    }
}

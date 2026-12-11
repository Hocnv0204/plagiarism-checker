package com.plagiarismchecker;

import com.fasterxml.jackson.databind.JsonNode;
import com.plagiarismchecker.service.wiki.WikipediaImportService;
import com.plagiarismchecker.service.wiki.WikipediaImportService.ImportResult;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Imports a small hand-written .bz2 dump (three articles) and checks an essay against it. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class WikipediaImportEndToEndTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) throws Exception {
        String dir = Files.createTempDirectory("plagiarism-uploads").toString();
        registry.add("app.storage-dir", () -> dir);
    }

    static final String VOLCANO = "A volcano is a rupture in the crust of a planetary-mass object, such as Earth,"
            + " that allows hot lava, volcanic ash, and gases to escape from a magma chamber below the surface."
            + " On Earth, volcanoes are most often found where tectonic plates are diverging or converging,"
            + " and most are found underwater. Erupting volcanoes can pose many hazards, not only in the"
            + " immediate vicinity of the eruption, because large eruptions can affect global temperature.";

    static final String GLACIER = "A glacier is a persistent body of dense ice that is constantly moving"
            + " downhill under its own weight. A glacier forms where the accumulation of snow exceeds its"
            + " ablation over many years, often centuries. It acquires distinguishing features, such as"
            + " crevasses and seracs, as it slowly flows and deforms under stresses induced by its weight.";

    private static String page(long id, String title, String text) {
        return "<page><title>" + title + "</title><ns>0</ns><id>" + id + "</id><revision><id>" + id
                + "</id><text xml:space=\"preserve\">{{Infobox|name=" + title + "}}'''" + text.replaceFirst(" ", "''' ")
                + "&lt;ref&gt;source&lt;/ref&gt;\n[[Category:Earth]]</text></revision></page>\n";
    }

    @Autowired
    private WikipediaImportService importer;

    @Autowired
    private MockMvc mvc;

    @Test
    void importedArticlesBecomeSourcesAndAreNotImportedTwice(@TempDir Path dir) throws Exception {
        Path dump = dir.resolve("enwiki-sample.xml.bz2");
        String xml = "<mediawiki>" + page(1, "Volcano", VOLCANO) + page(2, "Glacier", GLACIER)
                + page(3, "Stub", "Too short to be useful.") + "</mediawiki>";
        try (OutputStream out = new BZip2CompressorOutputStream(Files.newOutputStream(dump))) {
            out.write(xml.getBytes(StandardCharsets.UTF_8));
        }

        ImportResult first = importer.importDump(dump, 0, false);
        assertThat(first.read()).isEqualTo(3);
        assertThat(first.imported()).isEqualTo(2);
        assertThat(first.skipped()).isEqualTo(1);
        assertThat(importer.importDump(dump, 0, false).imported()).isZero();

        ApiClient api = new ApiClient(mvc);
        String essay = "Volcanoes are fascinating. " + VOLCANO + " I would like to visit one someday with my class.";
        long id = api.submit("Geography essay", essay, Map.of("addToCorpus", "false"));
        api.waitUntilDone(id);
        JsonNode top = api.report(id, "").get("sources").get(0);
        assertThat(top.get("sourceType").asText()).isEqualTo("WIKIPEDIA");
        assertThat(top.get("url").asText()).isEqualTo("https://en.wikipedia.org/wiki/Volcano");
        assertThat(top.get("title").asText()).isEqualTo("Volcano");
    }
}

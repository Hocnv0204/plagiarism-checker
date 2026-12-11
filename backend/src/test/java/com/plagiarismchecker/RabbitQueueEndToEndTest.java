package com.plagiarismchecker;

import com.fasterxml.jackson.databind.JsonNode;
import com.plagiarismchecker.service.queue.CheckJobListener;
import com.plagiarismchecker.service.queue.CheckJobQueue;
import com.plagiarismchecker.service.queue.RabbitCheckJobQueue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.file.Files;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Jobs travel through a real RabbitMQ broker (queue check.jobs) to the listener, as with a separate worker. */
@SpringBootTest(properties = {"app.queue.mode=rabbit", "app.role=all"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class RabbitQueueEndToEndTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer(DockerImageName.parse("rabbitmq:3.13-management"));

    @DynamicPropertySource
    static void storage(DynamicPropertyRegistry registry) throws Exception {
        String dir = Files.createTempDirectory("plagiarism-uploads").toString();
        registry.add("app.storage-dir", () -> dir);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ApplicationContext context;

    @Test
    void checksRunThroughTheBroker() throws Exception {
        assertThat(context.getBean(CheckJobQueue.class)).isInstanceOf(RabbitCheckJobQueue.class);
        assertThat(context.getBeansOfType(CheckJobListener.class)).hasSize(1);

        ApiClient api = new ApiClient(mvc);
        String text = "Ocean acidification happens when seawater absorbs carbon dioxide from the atmosphere,"
                + " which lowers its pH and makes it harder for corals and shellfish to build their skeletons.";
        long source = api.submit("Ocean source", text, Map.of("check", "false"));
        assertThat(api.waitUntilDone(source).get("status").asText()).isEqualTo("DONE");

        long id = api.submit("Copied essay", "In short, " + text, Map.of("addToCorpus", "false"));
        JsonNode doc = api.waitUntilDone(id);
        assertThat(doc.get("status").asText()).isEqualTo("DONE");
        assertThat(api.report(id, "").get("similarityPercent").asDouble()).isGreaterThan(80);
    }
}

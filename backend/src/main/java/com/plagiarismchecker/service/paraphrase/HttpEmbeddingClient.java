package com.plagiarismchecker.service.paraphrase;

import com.plagiarismchecker.config.AppProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Calls the embedding service (embedding-service/, POST /embed) in batches. */
@Component
public class HttpEmbeddingClient implements EmbeddingClient {

    record EmbedResponse(String model, int dimension, float[][] vectors) {
    }

    private final RestClient rest;
    private final int batchSize;

    public HttpEmbeddingClient(AppProperties properties) {
        AppProperties.Paraphrase p = properties.paraphrase();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(p.timeoutSeconds()));
        this.rest = RestClient.builder().baseUrl(p.embeddingServiceUrl()).requestFactory(factory).build();
        this.batchSize = p.batchSize();
    }

    @Override
    public float[][] embed(List<String> sentences) {
        List<float[]> out = new ArrayList<>(sentences.size());
        for (int from = 0; from < sentences.size(); from += batchSize) {
            List<String> batch = sentences.subList(from, Math.min(sentences.size(), from + batchSize));
            EmbedResponse response = rest.post().uri("/embed").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sentences", batch)).retrieve().body(EmbedResponse.class);
            if (response == null || response.vectors() == null || response.vectors().length != batch.size()) {
                throw new IllegalStateException("The embedding service returned no vectors or the wrong number.");
            }
            out.addAll(List.of(response.vectors()));
        }
        return out.toArray(new float[0][]);
    }
}

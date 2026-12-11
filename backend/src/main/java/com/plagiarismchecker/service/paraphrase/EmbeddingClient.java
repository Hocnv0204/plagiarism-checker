package com.plagiarismchecker.service.paraphrase;

import java.util.List;

/** Turns sentences into unit-length vectors (cosine similarity = dot product). */
public interface EmbeddingClient {

    float[][] embed(List<String> sentences);
}

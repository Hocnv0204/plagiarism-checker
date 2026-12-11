package com.plagiarismchecker.service;

import com.plagiarismchecker.core.report.SourcePassage;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.domain.Document;

import java.util.List;

/**
 * Step 6 (phase 2): catch paraphrase by comparing sentence embeddings. An implementation splits the
 * document into sentences, asks the embedding service (embedding-service/, bge-base-en-v1.5 on CPU)
 * for vectors, finds the nearest corpus sentences in pgvector and returns PARAPHRASE passages.
 */
public interface ParaphraseDetector {

    List<SourcePassage> detect(Document document, List<Token> tokens);

    /** Called when a document joins the corpus, so its sentence vectors can be stored. */
    void index(Document document, List<Token> tokens);
}

package com.plagiarismchecker.service.paraphrase;

import com.plagiarismchecker.config.AppProperties;
import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher;
import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.Hit;
import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.QuerySentence;
import com.plagiarismchecker.core.text.SentenceSplitter;
import com.plagiarismchecker.core.text.SentenceSplitter.Sentence;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.repo.SentenceEmbeddingStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits a document into sentences, embeds them (bge-base-en-v1.5 by default), looks up the 5 nearest
 * corpus sentences of each in pgvector and lets {@link ParaphraseMatcher} decide what is paraphrase.
 */
@Service
@ConditionalOnProperty(name = "app.paraphrase.enabled", havingValue = "true")
public class EmbeddingParaphraseDetector implements ParaphraseDetector {

    private static final int MAX_SENTENCE_WORDS = 60;

    private final EmbeddingClient embeddings;
    private final SentenceEmbeddingStore store;
    private final SentenceSplitter splitter;
    private final ParaphraseMatcher matcher;
    private final int neighbors;

    public EmbeddingParaphraseDetector(EmbeddingClient embeddings, SentenceEmbeddingStore store,
                                       AppProperties properties) {
        AppProperties.Paraphrase p = properties.paraphrase();
        this.embeddings = embeddings;
        this.store = store;
        this.splitter = new SentenceSplitter(p.minSentenceWords(), MAX_SENTENCE_WORDS);
        this.matcher = new ParaphraseMatcher(p.highThreshold(), p.lowThreshold());
        this.neighbors = p.neighbors();
    }

    @Override
    public List<Hit> detect(Document document, List<Token> tokens, boolean[] copyCovered) {
        List<Sentence> sentences = splitter.split(document.getText(), tokens);
        if (sentences.isEmpty()) {
            return List.of();
        }
        float[][] vectors = embeddings.embed(texts(document.getText(), sentences));
        List<QuerySentence> queries = new ArrayList<>(sentences.size());
        for (int i = 0; i < sentences.size(); i++) {
            Sentence s = sentences.get(i);
            queries.add(new QuerySentence(s.tokenStart(), s.tokenEnd(),
                    store.nearest(vectors[i], neighbors, document.getId())));
        }
        return matcher.match(queries, copyCovered);
    }

    @Override
    public void index(Document document, List<Token> tokens) {
        store.remove(document.getId());
        List<Sentence> sentences = splitter.split(document.getText(), tokens);
        if (!sentences.isEmpty()) {
            store.add(document.getId(), sentences, embeddings.embed(texts(document.getText(), sentences)));
        }
    }

    @Override
    public void remove(long documentId) {
        store.remove(documentId);
    }

    private static List<String> texts(String text, List<Sentence> sentences) {
        return sentences.stream().map(s -> s.text(text).replaceAll("\\s+", " ")).toList();
    }
}

package com.plagiarismchecker.core.search;

import com.plagiarismchecker.core.text.SentenceSplitter.Sentence;
import com.plagiarismchecker.core.text.Token;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Picks the sentences worth searching for on the web: the ones made of the rarest words. Common
 * sentences ("This essay will discuss...") find millions of pages; rare ones find the source.
 *
 * <p>A sentence's score is the mean inverse document frequency of its distinct words,
 * idf = ln((N + 1) / (df + 1)) + 1, where df comes from the corpus term statistics. Between 10 and 20
 * sentences are chosen (one for every 10 sentences of the document), then returned in text order.</p>
 */
public final class RareSentenceSelector {

    public static final int MIN_QUERIES = 10;
    public static final int MAX_QUERIES = 20;

    /** @param minWords sentences shorter than this make poor queries and are skipped */
    public record Scored(Sentence sentence, double score) {
    }

    private final int minWords;

    public RareSentenceSelector(int minWords) {
        this.minWords = minWords;
    }

    public static int queryCount(int sentences) {
        return Math.min(sentences, Math.max(MIN_QUERIES, Math.min(MAX_QUERIES, sentences / 10)));
    }

    /**
     * @param documentFrequency number of corpus documents containing a term (0 if unseen)
     * @param corpusSize        number of documents behind those counts
     */
    public List<Scored> select(List<Sentence> sentences, List<Token> tokens, ToIntFunction<String> documentFrequency,
                               long corpusSize) {
        List<Scored> scored = new ArrayList<>();
        for (Sentence s : sentences) {
            if (s.length() < minWords) {
                continue;
            }
            Set<String> terms = new HashSet<>();
            for (int i = s.tokenStart(); i < s.tokenEnd(); i++) {
                terms.add(tokens.get(i).term());
            }
            double sum = 0;
            for (String term : terms) {
                sum += Math.log((corpusSize + 1.0) / (documentFrequency.applyAsInt(term) + 1.0)) + 1;
            }
            scored.add(new Scored(s, sum / terms.size()));
        }
        int k = queryCount(scored.size());
        return scored.stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed()
                        .thenComparingInt(x -> x.sentence().tokenStart()))
                .limit(k)
                .sorted(Comparator.comparingInt(x -> x.sentence().tokenStart()))
                .toList();
    }
}

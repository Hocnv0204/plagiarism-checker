package com.plagiarismchecker.core.paraphrase;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Decides which sentences are paraphrased, from the nearest corpus sentences found by vector search.
 *
 * <ul>
 *   <li>A sentence matches if its best neighbour has cosine similarity ≥ {@code high} (0.85).</li>
 *   <li>A sentence whose best neighbour is only in [{@code low}, {@code high}) (0.75 to 0.85) matches
 *       only when the sentence before or after it matches the same source strongly. One loosely similar
 *       sentence is common; a run of them from the same source is not.</li>
 *   <li>Sentences already at least half covered by copy passages (verbatim or minor edits) are skipped,
 *       so the same words are not reported twice.</li>
 *   <li>Consecutive matched sentences from the same source are merged into one passage.</li>
 * </ul>
 */
public final class ParaphraseMatcher {

    /** A corpus sentence near the query sentence: source document, its token range and the cosine similarity. */
    public record Neighbor(long sourceId, int sourceStart, int sourceEnd, double similarity) {
    }

    public record QuerySentence(int tokenStart, int tokenEnd, List<Neighbor> neighbors) {
    }

    /** A paraphrased passage of the query, [queryStart, queryEnd), with its mean similarity. */
    public record Hit(long sourceId, int queryStart, int queryEnd, int sourceStart, int sourceEnd,
                      double similarity) {

        public int length() {
            return queryEnd - queryStart;
        }
    }

    private static final Comparator<Neighbor> BEST = Comparator.comparingDouble(Neighbor::similarity).reversed()
            .thenComparingLong(Neighbor::sourceId);

    private final double high;
    private final double low;

    public ParaphraseMatcher(double high, double low) {
        this.high = high;
        this.low = low;
    }

    /**
     * @param sentences   query sentences in text order, each with its nearest neighbours
     * @param copyCovered per query token: already covered by a verbatim or minor-edit passage
     */
    public List<Hit> match(List<QuerySentence> sentences, boolean[] copyCovered) {
        int n = sentences.size();
        Neighbor[] strong = new Neighbor[n];
        boolean[] skip = new boolean[n];
        for (int i = 0; i < n; i++) {
            QuerySentence s = sentences.get(i);
            skip[i] = coveredFraction(s, copyCovered) >= 0.5;
            if (!skip[i]) {
                strong[i] = s.neighbors().stream().filter(nb -> nb.similarity() >= high).min(BEST).orElse(null);
            }
        }
        Neighbor[] accepted = strong.clone();
        for (int i = 0; i < n; i++) {
            if (skip[i] || strong[i] != null) {
                continue;
            }
            Long prev = i > 0 && strong[i - 1] != null ? strong[i - 1].sourceId() : null;
            Long next = i + 1 < n && strong[i + 1] != null ? strong[i + 1].sourceId() : null;
            accepted[i] = sentences.get(i).neighbors().stream()
                    .filter(nb -> nb.similarity() >= low && nb.similarity() < high)
                    .filter(nb -> (prev != null && prev == nb.sourceId()) || (next != null && next == nb.sourceId()))
                    .min(BEST).orElse(null);
        }

        List<Hit> hits = new ArrayList<>();
        Hit open = null;
        double weighted = 0;
        for (int i = 0; i < n; i++) {
            Neighbor nb = accepted[i];
            QuerySentence s = sentences.get(i);
            if (nb == null) {
                if (open != null) {
                    hits.add(withMean(open, weighted));
                    open = null;
                }
                continue;
            }
            int len = s.tokenEnd() - s.tokenStart();
            if (open != null && open.sourceId() == nb.sourceId()) {
                open = new Hit(open.sourceId(), open.queryStart(), s.tokenEnd(),
                        Math.min(open.sourceStart(), nb.sourceStart()), Math.max(open.sourceEnd(), nb.sourceEnd()), 0);
                weighted += nb.similarity() * len;
            } else {
                if (open != null) {
                    hits.add(withMean(open, weighted));
                }
                open = new Hit(nb.sourceId(), s.tokenStart(), s.tokenEnd(), nb.sourceStart(), nb.sourceEnd(), 0);
                weighted = nb.similarity() * len;
            }
        }
        if (open != null) {
            hits.add(withMean(open, weighted));
        }
        return hits;
    }

    private static Hit withMean(Hit h, double weighted) {
        return new Hit(h.sourceId(), h.queryStart(), h.queryEnd(), h.sourceStart(), h.sourceEnd(),
                h.length() == 0 ? 0 : weighted / h.length());
    }

    private static double coveredFraction(QuerySentence s, boolean[] covered) {
        if (covered == null || s.tokenEnd() <= s.tokenStart()) {
            return 0;
        }
        int c = 0;
        for (int i = s.tokenStart(); i < s.tokenEnd() && i < covered.length; i++) {
            if (covered[i]) {
                c++;
            }
        }
        return (double) c / (s.tokenEnd() - s.tokenStart());
    }
}

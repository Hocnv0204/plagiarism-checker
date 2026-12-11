package com.plagiarismchecker.core.report;

import com.plagiarismchecker.core.match.MatchType;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns matched passages into the percentages shown on the report.
 *
 * <ul>
 *   <li>A word is covered if it lies in at least one kept passage and is not excluded.</li>
 *   <li>Similarity = covered words ÷ words left after exclusions. A word counts once even if it
 *       matches several sources.</li>
 *   <li>Each covered word is credited to the source whose containing passage is longest, so the
 *       per-source percentages add up exactly to the overall one.</li>
 *   <li>Verbatim, minor-edit and paraphrase words are also counted separately; the three add up to
 *       the overall percentage.</li>
 * </ul>
 */
public final class SimilarityCalculator {

    /** Coverage of the checked document. {@code owner[i]} is the source id credited with word i, or -1. */
    public record Coverage(int totalWords, int countedWords, int coveredWords, int verbatimWords,
                           int minorEditWords, int paraphraseWords, Map<Long, Integer> wordsBySource, long[] owner,
                           MatchType[] ownerType) {

        public int copyWords() {
            return verbatimWords + minorEditWords;
        }

        public double verbatimPercent() {
            return percent(verbatimWords);
        }

        public double minorEditPercent() {
            return percent(minorEditWords);
        }

        public double similarityPercent() {
            return percent(coveredWords);
        }

        public double copyPercent() {
            return percent(copyWords());
        }

        public double paraphrasePercent() {
            return percent(paraphraseWords);
        }

        public double sourcePercent(long sourceId) {
            return percent(wordsBySource.getOrDefault(sourceId, 0));
        }

        private double percent(int words) {
            return countedWords == 0 ? 0 : 100.0 * words / countedWords;
        }
    }

    private SimilarityCalculator() {
    }

    /**
     * @param totalWords number of words in the checked document
     * @param excluded   words the teacher excluded (quotes, references); may be null
     * @param passages   matched passages from all sources
     * @param minWords   passages shorter than this are ignored (teacher filter)
     */
    public static Coverage compute(int totalWords, boolean[] excluded, Collection<SourcePassage> passages,
                                   int minWords) {
        long[] owner = new long[totalWords];
        int[] ownerLength = new int[totalWords];
        MatchType[] ownerType = new MatchType[totalWords];
        java.util.Arrays.fill(owner, -1);
        for (SourcePassage p : passages) {
            if (p.length() < minWords) {
                continue;
            }
            for (int i = Math.max(0, p.queryStart()); i < Math.min(totalWords, p.queryEnd()); i++) {
                if (excluded != null && excluded[i]) {
                    continue;
                }
                boolean better = owner[i] == -1 || p.length() > ownerLength[i]
                        || (p.length() == ownerLength[i] && p.sourceId() < owner[i]);
                if (better) {
                    owner[i] = p.sourceId();
                    ownerLength[i] = p.length();
                    ownerType[i] = p.type();
                }
            }
        }
        int counted = 0;
        int covered = 0;
        int verbatim = 0;
        int minorEdit = 0;
        int paraphrase = 0;
        Map<Long, Integer> bySource = new LinkedHashMap<>();
        for (int i = 0; i < totalWords; i++) {
            if (excluded != null && excluded[i]) {
                continue;
            }
            counted++;
            if (owner[i] != -1) {
                covered++;
                bySource.merge(owner[i], 1, Integer::sum);
                switch (ownerType[i]) {
                    case VERBATIM -> verbatim++;
                    case MINOR_EDIT -> minorEdit++;
                    case PARAPHRASE -> paraphrase++;
                }
            }
        }
        return new Coverage(totalWords, counted, covered, verbatim, minorEdit, paraphrase, bySource, owner, ownerType);
    }
}

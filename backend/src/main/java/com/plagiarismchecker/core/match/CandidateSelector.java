package com.plagiarismchecker.core.match;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Step 4: pick the corpus documents worth aligning, by counting how many distinct fingerprints each
 * shares with the checked document. Fingerprints that are common across the corpus (boilerplate that
 * everyone writes) are ignored.
 */
public final class CandidateSelector {

    /** One posting of the inverted index: fingerprint {@code hash} occurs in {@code documentId}. */
    public record IndexHit(long hash, long documentId, int position) {
    }

    private CandidateSelector() {
    }

    /**
     * @param hits             index postings for the query's fingerprints
     * @param corpusSize       number of documents in the corpus
     * @param commonRatio      fingerprints found in more than this share of the corpus are ignored
     * @param commonMinCorpus  the common rule only applies from this corpus size on
     * @param minShared        minimum distinct shared fingerprints for a candidate
     * @param maxCandidates    keep at most this many candidates, best first
     * @return candidate document ids, most shared fingerprints first
     */
    public static List<Long> select(Collection<IndexHit> hits, long corpusSize, double commonRatio,
                                    int commonMinCorpus, int minShared, int maxCandidates) {
        Set<Long> common = commonHashes(hits, corpusSize, commonRatio, commonMinCorpus);
        Map<Long, Set<Long>> sharedByDoc = new HashMap<>();
        for (IndexHit hit : hits) {
            if (!common.contains(hit.hash())) {
                sharedByDoc.computeIfAbsent(hit.documentId(), id -> new HashSet<>()).add(hit.hash());
            }
        }
        return sharedByDoc.entrySet().stream()
                .filter(e -> e.getValue().size() >= minShared)
                .sorted((a, b) -> b.getValue().size() != a.getValue().size()
                        ? Integer.compare(b.getValue().size(), a.getValue().size())
                        : Long.compare(a.getKey(), b.getKey()))
                .limit(maxCandidates)
                .map(Map.Entry::getKey)
                .toList();
    }

    static Set<Long> commonHashes(Collection<IndexHit> hits, long corpusSize, double commonRatio,
                                  int commonMinCorpus) {
        Set<Long> common = new HashSet<>();
        if (corpusSize < commonMinCorpus) {
            return common;
        }
        Map<Long, Set<Long>> docsByHash = new HashMap<>();
        for (IndexHit hit : hits) {
            docsByHash.computeIfAbsent(hit.hash(), h -> new HashSet<>()).add(hit.documentId());
        }
        double limit = corpusSize * commonRatio;
        docsByHash.forEach((hash, docs) -> {
            if (docs.size() > limit) {
                common.add(hash);
            }
        });
        return common;
    }
}

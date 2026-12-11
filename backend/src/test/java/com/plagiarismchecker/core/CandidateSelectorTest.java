package com.plagiarismchecker.core;

import com.plagiarismchecker.core.match.CandidateSelector;
import com.plagiarismchecker.core.match.CandidateSelector.IndexHit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CandidateSelectorTest {

    @Test
    void ranksByDistinctSharedFingerprintsAndAppliesMinimum() {
        List<IndexHit> hits = List.of(
                new IndexHit(1, 10, 0), new IndexHit(2, 10, 5), new IndexHit(3, 10, 9), new IndexHit(4, 10, 12),
                new IndexHit(1, 20, 0), new IndexHit(2, 20, 4), new IndexHit(3, 20, 7),
                new IndexHit(1, 30, 0), new IndexHit(1, 30, 3)); // doc 30 shares only one distinct hash
        assertThat(CandidateSelector.select(hits, 3, 0.01, 100, 3, 50)).containsExactly(10L, 20L);
        assertThat(CandidateSelector.select(hits, 3, 0.01, 100, 3, 1)).containsExactly(10L);
    }

    @Test
    void ignoresFingerprintsCommonAcrossTheCorpus() {
        List<IndexHit> hits = new ArrayList<>();
        // Hash 99 is in 5 of 200 documents (2.5% > 1%): boilerplate.
        for (long doc = 1; doc <= 5; doc++) {
            hits.add(new IndexHit(99, doc, 0));
        }
        hits.add(new IndexHit(1, 1, 3));
        hits.add(new IndexHit(2, 1, 6));
        assertThat(CandidateSelector.select(hits, 200, 0.01, 100, 3, 50)).isEmpty();
        // Below the minimum corpus size the rule is off and document 1 qualifies.
        assertThat(CandidateSelector.select(hits, 50, 0.01, 100, 3, 50)).containsExactly(1L);
    }
}

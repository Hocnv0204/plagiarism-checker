package com.plagiarismchecker.core;

import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher;
import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.Hit;
import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.Neighbor;
import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.QuerySentence;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ParaphraseMatcherTest {

    private final ParaphraseMatcher matcher = new ParaphraseMatcher(0.85, 0.75);

    private static QuerySentence s(int start, int end, Neighbor... n) {
        return new QuerySentence(start, end, List.of(n));
    }

    @Test
    void strongMatchesAreKeptAndBelowLowIgnored() {
        List<Hit> hits = matcher.match(List.of(
                s(0, 10, new Neighbor(1, 0, 10, 0.90)),
                s(10, 20),
                s(20, 30, new Neighbor(2, 5, 15, 0.70))), null);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).sourceId()).isEqualTo(1);
        assertThat(hits.get(0).similarity()).isCloseTo(0.90, within(1e-9));
    }

    @Test
    void weakMatchCountsOnlyNextToAStrongMatchFromTheSameSource() {
        List<Hit> hits = matcher.match(List.of(
                s(0, 10, new Neighbor(1, 0, 10, 0.90)),
                s(10, 20, new Neighbor(1, 10, 20, 0.80)),   // kept: neighbour of a strong match from source 1
                s(30, 40, new Neighbor(2, 0, 10, 0.80)),    // dropped: no strong neighbour from source 2
                s(40, 50, new Neighbor(3, 0, 10, 0.80))),   // dropped: alone
                null);
        assertThat(hits).hasSize(1);
        Hit h = hits.get(0);
        assertThat(h.queryStart()).isEqualTo(0);
        assertThat(h.queryEnd()).isEqualTo(20);
        assertThat(h.sourceStart()).isEqualTo(0);
        assertThat(h.sourceEnd()).isEqualTo(20);
        assertThat(h.similarity()).isCloseTo(0.85, within(1e-9));
    }

    @Test
    void weakMatchBeforeAStrongOneAlsoCounts() {
        List<Hit> hits = matcher.match(List.of(
                s(0, 10, new Neighbor(4, 0, 10, 0.78)),
                s(10, 20, new Neighbor(4, 10, 20, 0.92))), null);
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).queryStart()).isZero();
    }

    @Test
    void sentencesMostlyCoveredByCopyAreSkipped() {
        boolean[] covered = new boolean[20];
        for (int i = 0; i < 6; i++) {
            covered[i] = true;
        }
        List<Hit> hits = matcher.match(List.of(
                s(0, 10, new Neighbor(1, 0, 10, 0.95)),
                s(10, 20, new Neighbor(2, 0, 10, 0.95))), covered);
        assertThat(hits).extracting(Hit::sourceId).containsExactly(2L);
    }

    @Test
    void bestNeighbourWinsAndDifferentSourcesSplitHits() {
        List<Hit> hits = matcher.match(List.of(
                s(0, 10, new Neighbor(1, 0, 10, 0.86), new Neighbor(2, 0, 10, 0.93)),
                s(10, 20, new Neighbor(1, 10, 20, 0.90))), null);
        assertThat(hits).extracting(Hit::sourceId).containsExactly(2L, 1L);
    }
}

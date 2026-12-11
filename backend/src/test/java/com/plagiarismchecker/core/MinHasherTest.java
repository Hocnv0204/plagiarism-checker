package com.plagiarismchecker.core;

import com.plagiarismchecker.core.minhash.MinHasher;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class MinHasherTest {

    private final MinHasher hasher = new MinHasher();

    /** Two sets of size n sharing about s·n/(1+s)·2 elements, so their Jaccard is about s. */
    private static long[][] pair(Random r, int n, double jaccard) {
        int shared = (int) Math.round(2 * n * jaccard / (1 + jaccard));
        long[] a = new long[n];
        long[] b = new long[n];
        for (int i = 0; i < n; i++) {
            a[i] = r.nextLong();
            b[i] = i < shared ? a[i] : r.nextLong();
        }
        return new long[][]{a, b};
    }

    private static double jaccard(long[] a, long[] b) {
        Set<Long> sa = new HashSet<>();
        Arrays.stream(a).forEach(sa::add);
        Set<Long> union = new HashSet<>(sa);
        int inter = 0;
        for (long x : b) {
            if (sa.contains(x)) {
                inter++;
            }
            union.add(x);
        }
        return (double) inter / union.size();
    }

    @Test
    void signatureHasExpectedShapeAndIsDeterministic() {
        long[] shingles = {1, 2, 3, 4, 5};
        long[] sig = hasher.signature(shingles);
        assertThat(sig).hasSize(MinHasher.NUM_HASHES);
        assertThat(new MinHasher().signature(shingles)).isEqualTo(sig);
        assertThat(MinHasher.bandKeys(sig)).hasSize(MinHasher.BANDS);
        assertThat(MinHasher.BANDS * MinHasher.ROWS).isEqualTo(MinHasher.NUM_HASHES);
    }

    @Test
    void estimateTracksTrueJaccard() {
        Random r = new Random(7);
        for (double target : new double[]{0.1, 0.3, 0.5, 0.8}) {
            long[][] p = pair(r, 2000, target);
            double truth = jaccard(p[0], p[1]);
            double est = MinHasher.estimateJaccard(hasher.signature(p[0]), hasher.signature(p[1]));
            assertThat(est).as("Jaccard %.2f", truth).isCloseTo(truth, within(0.12));
        }
    }

    @Test
    void bandCollisionRateFollowsTheSCurve() {
        Random r = new Random(11);
        for (double s : new double[]{0.2, 0.5, 0.8}) {
            int trials = 150;
            int hits = 0;
            for (int t = 0; t < trials; t++) {
                long[][] p = pair(r, 400, s);
                long[] ka = MinHasher.bandKeys(hasher.signature(p[0]));
                long[] kb = MinHasher.bandKeys(hasher.signature(p[1]));
                for (int i = 0; i < ka.length; i++) {
                    if (ka[i] == kb[i]) {
                        hits++;
                        break;
                    }
                }
            }
            double expected = MinHasher.candidateProbability(s);
            assertThat((double) hits / trials).as("s=%.1f expected %.3f", s, expected).isCloseTo(expected, within(0.12));
        }
        assertThat(MinHasher.candidateProbability(0.5)).isCloseTo(1 - Math.pow(1 - Math.pow(0.5, 4), 32), within(1e-12));
    }
}

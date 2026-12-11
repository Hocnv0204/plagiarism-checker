package com.plagiarismchecker.core.minhash;

import com.plagiarismchecker.core.fingerprint.Winnower;

import java.util.Arrays;

/**
 * MinHash signatures and LSH band keys for whole-document near-duplicate search.
 *
 * <p>128 hash functions are split into 32 bands of 4 rows. Two documents share at least one band key
 * with probability 1 − (1 − s⁴)³², where s is the Jaccard similarity of their shingle sets: about 5%
 * at s = 0.2, 50% at s = 0.39 and over 99.9% at s = 0.7. It is a cheap first filter that finds
 * documents copied wholesale even when the fingerprint index drops common hashes; passage alignment
 * still decides what is reported.</p>
 */
public final class MinHasher {

    public static final int NUM_HASHES = 128;
    public static final int BANDS = 32;
    public static final int ROWS = 4;

    private final long[] mult = new long[NUM_HASHES];
    private final long[] add = new long[NUM_HASHES];

    public MinHasher() {
        this(0x5DEECE66DL);
    }

    public MinHasher(long seed) {
        long state = seed;
        for (int i = 0; i < NUM_HASHES; i++) {
            state += 0x9E3779B97F4A7C15L;
            mult[i] = Winnower.fmix64(state) | 1L;
            state += 0x9E3779B97F4A7C15L;
            add[i] = Winnower.fmix64(state);
        }
    }

    /** The signature of a set of shingle hashes (duplicates are harmless). Empty input gives all MAX_VALUE. */
    public long[] signature(long[] shingleHashes) {
        long[] sig = new long[NUM_HASHES];
        Arrays.fill(sig, Long.MAX_VALUE);
        for (long x : shingleHashes) {
            for (int i = 0; i < NUM_HASHES; i++) {
                long h = Winnower.fmix64(x * mult[i] + add[i]) >>> 1;
                if (h < sig[i]) {
                    sig[i] = h;
                }
            }
        }
        return sig;
    }

    /** One key per band; two documents are candidates if any key at the same band index is equal. */
    public static long[] bandKeys(long[] signature) {
        long[] keys = new long[BANDS];
        for (int b = 0; b < BANDS; b++) {
            long h = 0xC2B2AE3D27D4EB4FL * (b + 1);
            for (int r = 0; r < ROWS; r++) {
                h = Winnower.fmix64(h ^ signature[b * ROWS + r]);
            }
            keys[b] = h;
        }
        return keys;
    }

    /** Fraction of equal signature positions: an unbiased estimate of Jaccard similarity. */
    public static double estimateJaccard(long[] a, long[] b) {
        int same = 0;
        for (int i = 0; i < NUM_HASHES; i++) {
            if (a[i] == b[i]) {
                same++;
            }
        }
        return (double) same / NUM_HASHES;
    }

    /** Probability that two documents with Jaccard similarity s share at least one band. */
    public static double candidateProbability(double s) {
        return 1 - Math.pow(1 - Math.pow(s, ROWS), BANDS);
    }
}

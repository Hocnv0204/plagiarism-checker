package com.plagiarismchecker.core.fingerprint;

import com.plagiarismchecker.core.text.Token;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Shingling plus winnowing (Schleimer, Wilkerson and Aiken, 2003), the algorithm behind MOSS.
 *
 * <p>Every run of k words is hashed to 64 bits. A window of w consecutive hashes slides over the
 * document and the smallest hash of each window is kept (the rightmost one on ties), recording each
 * selected position once. Guarantee: any shared run of at least w + k - 1 words yields at least one
 * shared fingerprint. Density is about 2 / (w + 1) of all shingles.
 */
public final class Winnower {

    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;
    private static final long MIX = 0x9E3779B97F4A7C15L;

    private final int k;
    private final int w;

    public Winnower(int shingleSize, int windowSize) {
        if (shingleSize < 1 || windowSize < 1) {
            throw new IllegalArgumentException("k and w must be positive");
        }
        this.k = shingleSize;
        this.w = windowSize;
    }

    /** Hash of every shingle; element i covers words i .. i + k - 1. */
    public long[] shingleHashes(List<Token> tokens) {
        int n = tokens.size() - k + 1;
        if (n <= 0) {
            return new long[0];
        }
        long[] wordHashes = new long[tokens.size()];
        for (int i = 0; i < tokens.size(); i++) {
            wordHashes[i] = wordHash(tokens.get(i).term());
        }
        long[] hashes = new long[n];
        for (int i = 0; i < n; i++) {
            long h = 0;
            for (int j = 0; j < k; j++) {
                h = h * MIX + wordHashes[i + j];
            }
            hashes[i] = fmix64(h);
        }
        return hashes;
    }

    /** Winnowed fingerprints, in order of position. */
    public List<Fingerprint> fingerprints(List<Token> tokens) {
        return winnow(shingleHashes(tokens));
    }

    List<Fingerprint> winnow(long[] hashes) {
        List<Fingerprint> result = new ArrayList<>();
        int n = hashes.length;
        if (n == 0) {
            return result;
        }
        if (n <= w) {
            // Shorter than one window: keep the single minimum.
            result.add(new Fingerprint(hashes[rightmostMin(hashes, 0, n)], rightmostMin(hashes, 0, n)));
            return result;
        }
        int lastSelected = -1;
        for (int start = 0; start + w <= n; start++) {
            int min = rightmostMin(hashes, start, start + w);
            if (min != lastSelected) {
                result.add(new Fingerprint(hashes[min], min));
                lastSelected = min;
            }
        }
        return result;
    }

    private static int rightmostMin(long[] hashes, int from, int to) {
        int best = from;
        for (int i = from + 1; i < to; i++) {
            if (Long.compareUnsigned(hashes[i], hashes[best]) <= 0) {
                best = i;
            }
        }
        return best;
    }

    static long wordHash(String term) {
        long h = FNV_OFFSET;
        for (byte b : term.getBytes(StandardCharsets.UTF_8)) {
            h ^= (b & 0xff);
            h *= FNV_PRIME;
        }
        return h;
    }

    /** MurmurHash3 finaliser: spreads the bits so the minimum is not biased. */
    public static long fmix64(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return h;
    }
}

package com.plagiarismchecker;

import com.plagiarismchecker.service.paraphrase.EmbeddingClient;

import java.util.List;
import java.util.Locale;

/**
 * Test stand-in for bge-base: a bag of words hashed into 768 dimensions. It is not semantic (it only
 * sees shared words, in any order), but it lets the tests drive the real pgvector search and the
 * paraphrase rules without downloading a model.
 */
public class HashingEmbeddingClient implements EmbeddingClient {

    public static final int DIM = 768;

    @Override
    public float[][] embed(List<String> texts) {
        float[][] out = new float[texts.size()][];
        for (int i = 0; i < texts.size(); i++) {
            float[] v = new float[DIM];
            for (String w : texts.get(i).toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
                if (w.isEmpty()) {
                    continue;
                }
                int h = w.hashCode() * 0x9E3779B1;
                v[Math.floorMod(h, DIM)] += (h >>> 31) == 0 ? 1 : -1;
            }
            double norm = 0;
            for (float x : v) {
                norm += x * x;
            }
            norm = Math.sqrt(norm);
            for (int d = 0; d < DIM && norm > 0; d++) {
                v[d] /= (float) norm;
            }
            out[i] = v;
        }
        return out;
    }
}

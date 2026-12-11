package com.plagiarismchecker.core;

import com.plagiarismchecker.core.fingerprint.Fingerprint;
import com.plagiarismchecker.core.fingerprint.Winnower;
import com.plagiarismchecker.core.text.Token;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class WinnowerTest {

    private static final int K = 5;
    private static final int W = 4;
    private final Winnower winnower = new Winnower(K, W);

    private static List<Token> words(List<String> terms) {
        List<Token> tokens = new ArrayList<>();
        int offset = 0;
        for (String t : terms) {
            tokens.add(new Token(t, offset, offset + t.length()));
            offset += t.length() + 1;
        }
        return tokens;
    }

    private static List<String> randomWords(Random random, int n) {
        List<String> words = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            words.add("w" + random.nextInt(5000));
        }
        return words;
    }

    private static Set<Long> hashes(List<Fingerprint> fps) {
        Set<Long> set = new HashSet<>();
        fps.forEach(f -> set.add(f.hash()));
        return set;
    }

    @Test
    void identicalTextGivesIdenticalFingerprints() {
        List<Token> a = words(List.of("the quick brown fox jumps over the lazy dog again and again".split(" ")));
        assertThat(winnower.fingerprints(a)).isEqualTo(winnower.fingerprints(a));
    }

    @Test
    void sharedRunOfGuaranteedLengthAlwaysSharesAFingerprint() {
        int guaranteed = W + K - 1; // 8 words
        Random random = new Random(42);
        for (int trial = 0; trial < 500; trial++) {
            List<String> shared = randomWords(random, guaranteed);
            List<String> a = new ArrayList<>(randomWords(random, 30 + random.nextInt(50)));
            List<String> b = new ArrayList<>(randomWords(random, 30 + random.nextInt(50)));
            a.addAll(random.nextInt(a.size()), shared);
            b.addAll(random.nextInt(b.size()), shared);
            Set<Long> common = hashes(winnower.fingerprints(words(a)));
            common.retainAll(hashes(winnower.fingerprints(words(b))));
            assertThat(common).as("trial %d", trial).isNotEmpty();
        }
    }

    @Test
    void keepsAboutTwoOutOfWPlusOneShingles() {
        List<String> text = randomWords(new Random(7), 20_000);
        int shingles = text.size() - K + 1;
        double density = (double) winnower.fingerprints(words(text)).size() / shingles;
        assertThat(density).isBetween(0.35, 0.45); // 2 / (w + 1) = 0.4
    }

    @Test
    void positionsAreIncreasingAndUnique() {
        List<Fingerprint> fps = winnower.fingerprints(words(randomWords(new Random(3), 500)));
        for (int i = 1; i < fps.size(); i++) {
            assertThat(fps.get(i).position()).isGreaterThan(fps.get(i - 1).position());
        }
    }

    @Test
    void shortTextsStillGetOneFingerprint() {
        assertThat(winnower.fingerprints(words(List.of("one", "two", "three", "four", "five")))).hasSize(1);
        assertThat(winnower.fingerprints(words(List.of("too", "short")))).isEmpty();
    }
}

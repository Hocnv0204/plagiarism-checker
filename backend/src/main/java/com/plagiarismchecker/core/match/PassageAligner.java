package com.plagiarismchecker.core.match;

import com.plagiarismchecker.core.DetectionSettings;
import com.plagiarismchecker.core.fingerprint.Fingerprint;
import com.plagiarismchecker.core.text.Token;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Step 5: passage alignment by "seed, chain, extend", the common frame of PAN text-alignment systems.
 *
 * <ol>
 *   <li>Seeds: every pair of positions (query, source) that share a fingerprint and whose k words
 *       really are equal (guards against hash collisions).</li>
 *   <li>Chain: seeds that stay on roughly the same diagonal and are at most {@code maxGap} words
 *       apart on both sides are joined, which keeps passages with a few changed words in one piece.</li>
 *   <li>Extend: each passage grows word by word at both ends; after a mismatch it may skip up to
 *       {@code maxExtensionSkip} words on each side if the texts then line up again.</li>
 *   <li>Passages shorter than {@code minPassageWords} on the query side are dropped.</li>
 *   <li>Each passage is scored by its word-level longest common subsequence: at or above the
 *       verbatim threshold it is VERBATIM, below it MINOR_EDIT.</li>
 * </ol>
 */
public final class PassageAligner {

    /** A shingle that occurs more often than this in one document is too repetitive to seed. */
    private static final int MAX_OCCURRENCES_PER_HASH = 8;
    /** After a skip, this many consecutive equal words confirm that the texts line up again. */
    private static final int RESYNC_CONFIRM = 3;

    private final DetectionSettings settings;

    public PassageAligner(DetectionSettings settings) {
        this.settings = settings;
    }

    public List<Passage> align(List<Token> query, List<Token> source,
                               List<Fingerprint> queryFingerprints, List<Fingerprint> sourceFingerprints) {
        String[] q = terms(query);
        String[] s = terms(source);
        List<int[]> seeds = seeds(q, s, queryFingerprints, sourceFingerprints);
        List<int[]> chained = chain(seeds);
        List<int[]> extended = new ArrayList<>();
        for (int[] p : chained) {
            extended.add(extend(p, q, s));
        }
        List<int[]> merged = mergeOverlapping(extended);
        List<Passage> passages = new ArrayList<>();
        for (int[] p : merged) {
            int qLen = p[1] - p[0];
            if (qLen < settings.minPassageWords()) {
                continue;
            }
            int lcs = lcs(q, p[0], p[1], s, p[2], p[3]);
            double ratio = (double) lcs / qLen;
            MatchType type = ratio >= settings.verbatimThreshold() ? MatchType.VERBATIM : MatchType.MINOR_EDIT;
            passages.add(new Passage(p[0], p[1], p[2], p[3], lcs, type));
        }
        return passages;
    }

    /** Seeds as {qStart, qEnd, sStart, sEnd}. */
    private List<int[]> seeds(String[] q, String[] s, List<Fingerprint> qf, List<Fingerprint> sf) {
        int k = settings.shingleSize();
        Map<Long, List<Integer>> sourcePositions = new HashMap<>();
        for (Fingerprint f : sf) {
            sourcePositions.computeIfAbsent(f.hash(), h -> new ArrayList<>()).add(f.position());
        }
        Map<Long, Integer> queryCounts = new HashMap<>();
        for (Fingerprint f : qf) {
            queryCounts.merge(f.hash(), 1, Integer::sum);
        }
        List<int[]> seeds = new ArrayList<>();
        for (Fingerprint f : qf) {
            List<Integer> positions = sourcePositions.get(f.hash());
            if (positions == null || positions.size() > MAX_OCCURRENCES_PER_HASH
                    || queryCounts.get(f.hash()) > MAX_OCCURRENCES_PER_HASH) {
                continue;
            }
            for (int sp : positions) {
                if (sameWords(q, f.position(), s, sp, k)) {
                    seeds.add(new int[]{f.position(), f.position() + k, sp, sp + k});
                }
            }
        }
        seeds.sort(Comparator.<int[]>comparingInt(a -> a[0]).thenComparingInt(a -> a[2]));
        return seeds;
    }

    private List<int[]> chain(List<int[]> seeds) {
        int gap = settings.maxGap();
        List<int[]> passages = new ArrayList<>();
        for (int[] seed : seeds) {
            int[] best = null;
            int bestCost = Integer.MAX_VALUE;
            for (int[] p : passages) {
                int qGap = seed[0] - p[1];
                int sGap = seed[2] - p[3];
                boolean forward = seed[0] >= p[0] && seed[2] >= p[2];
                boolean close = qGap <= gap && sGap <= gap;
                int drift = Math.abs((seed[2] - seed[0]) - (p[3] - p[1]));
                if (forward && close && drift <= gap) {
                    int cost = Math.max(qGap, 0) + Math.max(sGap, 0) + drift;
                    if (cost < bestCost) {
                        bestCost = cost;
                        best = p;
                    }
                }
            }
            if (best == null) {
                passages.add(seed.clone());
            } else {
                best[1] = Math.max(best[1], seed[1]);
                best[3] = Math.max(best[3], seed[3]);
            }
        }
        return passages;
    }

    private int[] extend(int[] p, String[] q, String[] s) {
        int[] r = p.clone();
        int skip = settings.maxExtensionSkip();
        // Forward.
        int i = r[1];
        int j = r[3];
        while (true) {
            while (i < q.length && j < s.length && q[i].equals(s[j])) {
                i++;
                j++;
            }
            r[1] = i;
            r[3] = j;
            int[] resync = resyncForward(q, s, i, j, skip);
            if (resync == null) {
                break;
            }
            i = resync[0];
            j = resync[1];
        }
        // Backward.
        i = r[0] - 1;
        j = r[2] - 1;
        while (true) {
            while (i >= 0 && j >= 0 && q[i].equals(s[j])) {
                i--;
                j--;
            }
            r[0] = i + 1;
            r[2] = j + 1;
            int[] resync = resyncBackward(q, s, i, j, skip);
            if (resync == null) {
                break;
            }
            i = resync[0];
            j = resync[1];
        }
        return r;
    }

    /** After a mismatch at (i, j), find the nearest skip that lines the texts up again. */
    private static int[] resyncForward(String[] q, String[] s, int i, int j, int maxSkip) {
        if (i >= q.length || j >= s.length) {
            return null;
        }
        for (int total = 1; total <= 2 * maxSkip; total++) {
            for (int a = Math.max(0, total - maxSkip); a <= Math.min(maxSkip, total); a++) {
                int b = total - a;
                int qi = i + a;
                int sj = j + b;
                int run = 0;
                while (qi + run < q.length && sj + run < s.length && q[qi + run].equals(s[sj + run])
                        && run < RESYNC_CONFIRM) {
                    run++;
                }
                boolean atEnd = qi + run == q.length || sj + run == s.length;
                if (run >= RESYNC_CONFIRM || (run >= 2 && atEnd)) {
                    return new int[]{qi, sj};
                }
            }
        }
        return null;
    }

    private static int[] resyncBackward(String[] q, String[] s, int i, int j, int maxSkip) {
        if (i < 0 || j < 0) {
            return null;
        }
        for (int total = 1; total <= 2 * maxSkip; total++) {
            for (int a = Math.max(0, total - maxSkip); a <= Math.min(maxSkip, total); a++) {
                int b = total - a;
                int qi = i - a;
                int sj = j - b;
                int run = 0;
                while (qi - run >= 0 && sj - run >= 0 && q[qi - run].equals(s[sj - run])
                        && run < RESYNC_CONFIRM) {
                    run++;
                }
                boolean atStart = qi - run < 0 || sj - run < 0;
                if (run >= RESYNC_CONFIRM || (run >= 2 && atStart)) {
                    return new int[]{qi, sj};
                }
            }
        }
        return null;
    }

    private static List<int[]> mergeOverlapping(List<int[]> passages) {
        List<int[]> sorted = new ArrayList<>(passages);
        sorted.sort(Comparator.<int[]>comparingInt(a -> a[0]).thenComparingInt(a -> a[2]));
        List<int[]> merged = new ArrayList<>();
        for (int[] p : sorted) {
            int[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && p[0] < last[1] && p[2] < last[3] && p[2] >= last[2]) {
                last[1] = Math.max(last[1], p[1]);
                last[3] = Math.max(last[3], p[3]);
            } else {
                merged.add(p.clone());
            }
        }
        return merged;
    }

    private static boolean sameWords(String[] q, int qi, String[] s, int si, int k) {
        if (qi + k > q.length || si + k > s.length) {
            return false;
        }
        for (int x = 0; x < k; x++) {
            if (!q[qi + x].equals(s[si + x])) {
                return false;
            }
        }
        return true;
    }

    /** Length of the longest common subsequence of q[qs, qe) and s[ss, se), in O(n·m) time, O(m) memory. */
    static int lcs(String[] q, int qs, int qe, String[] s, int ss, int se) {
        int m = se - ss;
        int[] prev = new int[m + 1];
        int[] cur = new int[m + 1];
        for (int x = qs; x < qe; x++) {
            for (int y = 1; y <= m; y++) {
                cur[y] = q[x].equals(s[ss + y - 1]) ? prev[y - 1] + 1 : Math.max(prev[y], cur[y - 1]);
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[m];
    }

    private static String[] terms(List<Token> tokens) {
        String[] t = new String[tokens.size()];
        for (int i = 0; i < t.length; i++) {
            t[i] = tokens.get(i).term();
        }
        return t;
    }
}

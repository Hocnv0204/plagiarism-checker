package com.plagiarismchecker.core.match;

/**
 * A matched passage between the checked document (query) and one source. Token ranges are
 * half-open: [start, end).
 *
 * @param matchedWords words that match exactly (longest common subsequence of the two sides)
 */
public record Passage(int queryStart, int queryEnd, int sourceStart, int sourceEnd,
                      int matchedWords, MatchType type) {

    public int queryLength() {
        return queryEnd - queryStart;
    }

    public double matchRatio() {
        return queryLength() == 0 ? 0 : (double) matchedWords / queryLength();
    }
}

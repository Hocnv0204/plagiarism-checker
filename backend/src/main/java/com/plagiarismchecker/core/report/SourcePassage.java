package com.plagiarismchecker.core.report;

import com.plagiarismchecker.core.match.MatchType;

/** A matched passage of the checked document, tagged with the source it came from. */
public record SourcePassage(long sourceId, int queryStart, int queryEnd, MatchType type) {

    public int length() {
        return queryEnd - queryStart;
    }
}

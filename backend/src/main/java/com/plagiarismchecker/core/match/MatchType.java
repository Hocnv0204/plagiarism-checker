package com.plagiarismchecker.core.match;

/** How a matched passage relates to its source. */
public enum MatchType {
    /** Word-for-word copy (match ratio at or above the verbatim threshold). */
    VERBATIM,
    /** Copy with a few words changed, inserted or removed. */
    MINOR_EDIT,
    /** Same meaning, different words (found by the embedding stage, not by fingerprints). */
    PARAPHRASE
}

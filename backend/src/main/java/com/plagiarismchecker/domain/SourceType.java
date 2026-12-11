package com.plagiarismchecker.domain;

/** Where a document came from. */
public enum SourceType {
    /** Uploaded or pasted by a user. */
    SUBMISSION,
    /** A web page found by source search and fetched. */
    WEB,
    /** An article imported from a Wikipedia dump. */
    WIKIPEDIA
}

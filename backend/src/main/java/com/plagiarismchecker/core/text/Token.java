package com.plagiarismchecker.core.text;

/**
 * One word of a document.
 *
 * @param term  normalised form used for matching (lower case, NFKC, homoglyphs folded, optionally stemmed)
 * @param start start offset (inclusive) of the word in the original text
 * @param end   end offset (exclusive) of the word in the original text
 */
public record Token(String term, int start, int end) {
}

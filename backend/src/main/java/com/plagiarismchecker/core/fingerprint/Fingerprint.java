package com.plagiarismchecker.core.fingerprint;

/**
 * A selected shingle hash.
 *
 * @param hash     64-bit hash of k consecutive words
 * @param position index of the first word of the shingle
 */
public record Fingerprint(long hash, int position) {
}

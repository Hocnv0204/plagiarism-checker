package com.plagiarismchecker.core;

/**
 * Tunable parameters of the detection pipeline. The defaults are the starting values from the
 * design document; they must be re-tuned on PAN data and real essays.
 *
 * @param shingleSize          k: words per shingle
 * @param windowSize           w: winnowing window (hashes). Any shared run of w + k - 1 words is caught.
 * @param maxGap               max words skipped on either side when chaining two seeds into one passage
 * @param minPassageWords      passages shorter than this (query side) are dropped as coincidence
 * @param minSharedFingerprints a corpus document needs at least this many shared fingerprints to be a candidate
 * @param maxCandidates        at most this many candidate documents go to passage alignment
 * @param commonFingerprintRatio a fingerprint present in more than this share of the corpus is ignored
 * @param commonFingerprintMinCorpus the common-fingerprint rule only applies once the corpus has this many documents
 * @param verbatimThreshold    passages whose word match ratio is at least this are labelled VERBATIM
 * @param maxExtensionSkip     while extending a passage, how many words may be skipped on each side to resynchronise
 * @param stemming             apply the Porter stemmer before fingerprinting
 */
public record DetectionSettings(
        int shingleSize,
        int windowSize,
        int maxGap,
        int minPassageWords,
        int minSharedFingerprints,
        int maxCandidates,
        double commonFingerprintRatio,
        int commonFingerprintMinCorpus,
        double verbatimThreshold,
        int maxExtensionSkip,
        boolean stemming) {

    public static DetectionSettings defaults() {
        return new DetectionSettings(5, 4, 10, 12, 3, 50, 0.01, 100, 0.9, 3, false);
    }

    /** Length of the shortest shared run that winnowing is guaranteed to detect. */
    public int guaranteedMatchLength() {
        return windowSize + shingleSize - 1;
    }
}

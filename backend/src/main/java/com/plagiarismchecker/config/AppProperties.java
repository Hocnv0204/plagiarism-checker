package com.plagiarismchecker.config;

import com.plagiarismchecker.core.DetectionSettings;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code app.*} in application.yml. Every value can be overridden with an
 * environment variable, e.g. {@code APP_DETECTION_SHINGLE_SIZE=6}.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(String storageDir, int workerThreads, Detection detection, Paraphrase paraphrase,
                            WebSearch webSearch) {

    public AppProperties {
        if (storageDir == null) {
            storageDir = "./data/uploads";
        }
        if (workerThreads <= 0) {
            workerThreads = 2;
        }
        if (detection == null) {
            detection = new Detection(null, null, null, null, null, null, null, null, null, null, null);
        }
        if (paraphrase == null) {
            paraphrase = new Paraphrase(false, "http://localhost:8000");
        }
        if (webSearch == null) {
            webSearch = new WebSearch("none");
        }
    }

    public record Detection(Integer shingleSize, Integer windowSize, Integer maxGap, Integer minPassageWords,
                            Integer minSharedFingerprints, Integer maxCandidates, Double commonFingerprintRatio,
                            Integer commonFingerprintMinCorpus, Double verbatimThreshold, Integer maxExtensionSkip,
                            Boolean stemming) {

        public DetectionSettings toSettings() {
            DetectionSettings d = DetectionSettings.defaults();
            return new DetectionSettings(
                    shingleSize != null ? shingleSize : d.shingleSize(),
                    windowSize != null ? windowSize : d.windowSize(),
                    maxGap != null ? maxGap : d.maxGap(),
                    minPassageWords != null ? minPassageWords : d.minPassageWords(),
                    minSharedFingerprints != null ? minSharedFingerprints : d.minSharedFingerprints(),
                    maxCandidates != null ? maxCandidates : d.maxCandidates(),
                    commonFingerprintRatio != null ? commonFingerprintRatio : d.commonFingerprintRatio(),
                    commonFingerprintMinCorpus != null ? commonFingerprintMinCorpus : d.commonFingerprintMinCorpus(),
                    verbatimThreshold != null ? verbatimThreshold : d.verbatimThreshold(),
                    maxExtensionSkip != null ? maxExtensionSkip : d.maxExtensionSkip(),
                    stemming != null ? stemming : d.stemming());
        }
    }

    /** Stage 6 (paraphrase via embeddings). Off in phase 1. */
    public record Paraphrase(boolean enabled, String embeddingServiceUrl) {
    }

    /** Stage 7 (web source search). Provider: none | anthropic | brave. Only "none" exists in phase 1. */
    public record WebSearch(String provider) {
    }
}

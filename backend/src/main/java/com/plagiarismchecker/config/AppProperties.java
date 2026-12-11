package com.plagiarismchecker.config;

import com.plagiarismchecker.core.DetectionSettings;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code app.*} in application.yml. Every value can be overridden with an
 * environment variable, e.g. {@code APP_DETECTION_SHINGLE_SIZE=6}.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(String storageDir, int workerThreads, String role, Queue queue, Detection detection,
                            Paraphrase paraphrase, MinHash minhash, WebSearch webSearch, Ocr ocr) {

    public AppProperties {
        if (storageDir == null) {
            storageDir = "./data/uploads";
        }
        if (workerThreads <= 0) {
            workerThreads = 2;
        }
        if (role == null || role.isBlank()) {
            role = "all";
        }
        if (queue == null) {
            queue = new Queue(null);
        }
        if (detection == null) {
            detection = new Detection(null, null, null, null, null, null, null, null, null, null, null);
        }
        if (paraphrase == null) {
            paraphrase = new Paraphrase(false, null, null, null, null, null, null, null);
        }
        if (minhash == null) {
            minhash = new MinHash(null, null);
        }
        if (webSearch == null) {
            webSearch = new WebSearch(null, null, null, null, null, null, null);
        }
        if (ocr == null) {
            ocr = new Ocr(null, null);
        }
    }

    /** {@code inline}: checks run on a thread pool in this process. {@code rabbit}: jobs go through RabbitMQ. */
    public record Queue(String mode) {
        public Queue {
            mode = mode == null || mode.isBlank() ? "inline" : mode.strip().toLowerCase();
        }

        public boolean rabbit() {
            return "rabbit".equals(mode);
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

    /**
     * Step 6: paraphrase via sentence embeddings. A sentence matches at cosine ≥ {@code high}; between
     * {@code low} and {@code high} only next to a strong match from the same source.
     */
    public record Paraphrase(boolean enabled, String embeddingServiceUrl, Double highThreshold, Double lowThreshold,
                             Integer neighbors, Integer minSentenceWords, Integer batchSize, Integer timeoutSeconds) {
        public Paraphrase {
            embeddingServiceUrl = embeddingServiceUrl == null ? "http://localhost:8000" : embeddingServiceUrl;
            highThreshold = highThreshold == null ? 0.85 : highThreshold;
            lowThreshold = lowThreshold == null ? 0.75 : lowThreshold;
            neighbors = neighbors == null ? 5 : neighbors;
            minSentenceWords = minSentenceWords == null ? 5 : minSentenceWords;
            batchSize = batchSize == null ? 128 : batchSize;
            timeoutSeconds = timeoutSeconds == null ? 300 : timeoutSeconds;
        }
    }

    /** Whole-document MinHash + LSH candidates, added to the fingerprint candidates. */
    public record MinHash(Boolean enabled, Integer maxCandidates) {
        public MinHash {
            enabled = enabled == null || enabled;
            maxCandidates = maxCandidates == null ? 20 : maxCandidates;
        }
    }

    /**
     * Step 7: web source search. Provider: none | anthropic | brave. Keys come from the environment
     * (ANTHROPIC_API_KEY, BRAVE_SEARCH_API_KEY), never from the repository.
     */
    public record WebSearch(String provider, Integer maxPages, Integer resultsPerQuery, Boolean allowPrivateAddresses,
                            Integer maxPageBytes, Anthropic anthropic, Brave brave) {
        public WebSearch {
            provider = provider == null || provider.isBlank() ? "none" : provider.strip().toLowerCase();
            maxPages = maxPages == null ? 10 : maxPages;
            resultsPerQuery = resultsPerQuery == null ? 3 : resultsPerQuery;
            allowPrivateAddresses = allowPrivateAddresses != null && allowPrivateAddresses;
            maxPageBytes = maxPageBytes == null ? 5_000_000 : maxPageBytes;
            anthropic = anthropic == null ? new Anthropic(null, null, null) : anthropic;
            brave = brave == null ? new Brave(null, null, null) : brave;
        }
    }

    public record Anthropic(String apiKey, String baseUrl, String model) {
        public Anthropic {
            baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://api.anthropic.com" : baseUrl;
            model = model == null || model.isBlank() ? "claude-opus-5-5" : model;
        }
    }

    public record Brave(String apiKey, String baseUrl, Long delayMs) {
        public Brave {
            baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://api.search.brave.com" : baseUrl;
            delayMs = delayMs == null ? 1100L : delayMs;
        }
    }

    /** OCR of scanned PDFs and images with Tesseract (used only if the tesseract command is installed). */
    public record Ocr(Boolean enabled, String language) {
        public Ocr {
            enabled = enabled == null || enabled;
            language = language == null || language.isBlank() ? "eng" : language;
        }
    }
}

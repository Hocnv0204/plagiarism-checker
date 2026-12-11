package com.plagiarismchecker.service;

import com.plagiarismchecker.config.AppProperties;
import com.plagiarismchecker.core.DetectionSettings;
import com.plagiarismchecker.core.fingerprint.Fingerprint;
import com.plagiarismchecker.core.fingerprint.Winnower;
import com.plagiarismchecker.core.match.CandidateSelector;
import com.plagiarismchecker.core.match.CandidateSelector.IndexHit;
import com.plagiarismchecker.core.match.MatchType;
import com.plagiarismchecker.core.match.Passage;
import com.plagiarismchecker.core.match.PassageAligner;
import com.plagiarismchecker.core.minhash.MinHasher;
import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.Hit;
import com.plagiarismchecker.core.report.SimilarityCalculator;
import com.plagiarismchecker.core.report.SourcePassage;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;
import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.domain.MatchPassageEntity;
import com.plagiarismchecker.repo.DocumentRepository;
import com.plagiarismchecker.repo.FingerprintIndex;
import com.plagiarismchecker.repo.MatchPassageRepository;
import com.plagiarismchecker.repo.MinHashIndex;
import com.plagiarismchecker.repo.TermStats;
import com.plagiarismchecker.service.paraphrase.ParaphraseDetector;
import com.plagiarismchecker.service.search.WebSourceDiscovery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The detection pipeline for one document:
 * extract text (with OCR for scans) → tokenise → winnow → [search the web for sources] → find
 * candidates (fingerprint index + MinHash LSH) → align passages → find paraphrase by sentence
 * embeddings → store passages and the score → add the document to the corpus if requested
 * (fingerprints, MinHash bands, term statistics, sentence vectors).
 */
@Service
public class CheckService {

    private static final Logger log = LoggerFactory.getLogger(CheckService.class);

    private final DocumentRepository documents;
    private final MatchPassageRepository passages;
    private final FingerprintIndex index;
    private final MinHashIndex minHashIndex;
    private final TermStats termStats;
    private final StorageService storage;
    private final TextExtractor extractor;
    private final ParaphraseDetector paraphraseDetector;
    private final WebSourceDiscovery webSources;
    private final DetectionSettings settings;
    private final AppProperties.MinHash minHashSettings;
    private final TransactionTemplate tx;
    private final Tokenizer tokenizer;
    private final Winnower winnower;
    private final PassageAligner aligner;
    private final MinHasher minHasher = new MinHasher();

    public CheckService(DocumentRepository documents, MatchPassageRepository passages, FingerprintIndex index,
                        MinHashIndex minHashIndex, TermStats termStats, StorageService storage,
                        TextExtractor extractor, ParaphraseDetector paraphraseDetector,
                        WebSourceDiscovery webSources, DetectionSettings settings, AppProperties properties,
                        TransactionTemplate tx) {
        this.documents = documents;
        this.passages = passages;
        this.index = index;
        this.minHashIndex = minHashIndex;
        this.termStats = termStats;
        this.storage = storage;
        this.extractor = extractor;
        this.paraphraseDetector = paraphraseDetector;
        this.webSources = webSources;
        this.settings = settings;
        this.minHashSettings = properties.minhash();
        this.tx = tx;
        this.tokenizer = new Tokenizer(settings.stemming());
        this.winnower = new Winnower(settings.shingleSize(), settings.windowSize());
        this.aligner = new PassageAligner(settings);
    }

    public Tokenizer tokenizer() {
        return tokenizer;
    }

    public Winnower winnower() {
        return winnower;
    }

    public DetectionSettings settings() {
        return settings;
    }

    public void process(long documentId) {
        process(documentId, true);
    }

    /**
     * @param indexEmbeddings store sentence vectors if the document joins the corpus (the Wikipedia
     *                        import can skip this, as embedding millions of sentences on CPU is slow)
     */
    public void process(long documentId, boolean indexEmbeddings) {
        Document doc = documents.findById(documentId).orElse(null);
        if (doc == null) {
            return;
        }
        try {
            doc.setStatus(DocumentStatus.PROCESSING);
            documents.save(doc);
            long started = System.currentTimeMillis();

            if (doc.getText() == null) {
                doc.setText(extractor.extract(storage.read(doc.getStoragePath()), doc.getOriginalFilename()));
            }
            List<Token> tokens = tokenizer.tokenize(doc.getText());
            if (tokens.isEmpty()) {
                throw new IllegalStateException("No text could be read from this document.");
            }
            doc.setWordCount(tokens.size());
            List<Fingerprint> fingerprints = winnower.fingerprints(tokens);
            long[] bandKeys = MinHasher.bandKeys(minHasher.signature(winnower.shingleHashes(tokens)));
            List<String> notes = new ArrayList<>();

            List<MatchPassageEntity> found = new ArrayList<>();
            if (doc.isCheckRequested()) {
                if (doc.isWebSearch()) {
                    searchWeb(doc, tokens, notes);
                }
                found = findMatches(doc, tokens, fingerprints, bandKeys, notes);
            }
            Set<String> terms = new LinkedHashSet<>();
            tokens.forEach(t -> terms.add(t.term()));
            List<MatchPassageEntity> toSave = found;
            tx.executeWithoutResult(status -> {
                passages.deleteByDocumentId(doc.getId());
                passages.saveAll(toSave);
                if (index.remove(doc.getId()) > 0) {
                    termStats.add(terms, -1);
                }
                minHashIndex.remove(doc.getId());
                if (doc.isInCorpus()) {
                    index.add(doc.getId(), fingerprints);
                    if (minHashSettings.enabled()) {
                        minHashIndex.add(doc.getId(), bandKeys);
                    }
                    termStats.add(terms, 1);
                }
                if (doc.isCheckRequested()) {
                    List<SourcePassage> sp = toSave.stream().map(p -> new SourcePassage(
                            p.getSourceDocumentId(), p.getQueryStart(), p.getQueryEnd(), p.getMatchType())).toList();
                    doc.setSimilarityPercent(SimilarityCalculator.compute(tokens.size(), null, sp,
                            settings.minPassageWords()).similarityPercent());
                }
                doc.setStatus(DocumentStatus.DONE);
                doc.setErrorMessage(notes.isEmpty() ? null : String.join(" ", notes));
                doc.setCompletedAt(Instant.now());
                documents.save(doc);
            });
            try {
                if (doc.isInCorpus() && indexEmbeddings) {
                    paraphraseDetector.index(doc, tokens);
                } else {
                    paraphraseDetector.remove(doc.getId());
                }
            } catch (RuntimeException e) {
                log.warn("Document {}: sentence vectors not stored: {}", doc.getId(), e.getMessage());
            }
            log.info("Document {} done: {} words, {} fingerprints, {} passages, {} ms", doc.getId(),
                    tokens.size(), fingerprints.size(), found.size(), System.currentTimeMillis() - started);
        } catch (RuntimeException e) {
            log.warn("Document {} failed", documentId, e);
            doc.setStatus(DocumentStatus.FAILED);
            doc.setErrorMessage(e.getMessage());
            doc.setCompletedAt(Instant.now());
            documents.save(doc);
        }
    }

    private void searchWeb(Document doc, List<Token> tokens, List<String> notes) {
        if (!webSources.enabled()) {
            notes.add("Web search is not configured on the server (APP_WEB_SEARCH_PROVIDER), so only the "
                    + "stored corpus was checked.");
            return;
        }
        try {
            WebSourceDiscovery.Discovery d = webSources.discover(doc, tokens);
            for (Long id : d.newDocumentIds()) {
                process(id, true);
            }
            log.info("Document {}: web search found {} results, stored {} new pages, reused {}", doc.getId(),
                    d.results().size(), d.newDocumentIds().size(), d.reused());
        } catch (RuntimeException e) {
            log.warn("Document {}: web search failed", doc.getId(), e);
            notes.add("Web search failed (" + e.getMessage() + "), so only the stored corpus was checked.");
        }
    }

    private List<MatchPassageEntity> findMatches(Document doc, List<Token> tokens, List<Fingerprint> fingerprints,
                                                 long[] bandKeys, List<String> notes) {
        List<IndexHit> hits = index.lookup(fingerprints, doc.getId());
        long corpusSize = documents.countByInCorpusTrueAndStatus(DocumentStatus.DONE);
        Set<Long> candidates = new LinkedHashSet<>(CandidateSelector.select(hits, corpusSize,
                settings.commonFingerprintRatio(), settings.commonFingerprintMinCorpus(),
                settings.minSharedFingerprints(), settings.maxCandidates()));
        if (minHashSettings.enabled()) {
            candidates.addAll(minHashIndex.candidates(bandKeys, doc.getId(), minHashSettings.maxCandidates()));
        }

        List<MatchPassageEntity> result = new ArrayList<>();
        boolean[] copyCovered = new boolean[tokens.size()];
        for (Long candidateId : candidates) {
            Document source = documents.findById(candidateId).orElse(null);
            if (source == null || source.getText() == null) {
                continue;
            }
            List<Token> sourceTokens = tokenizer.tokenize(source.getText());
            List<Fingerprint> sourceFingerprints = winnower.fingerprints(sourceTokens);
            for (Passage p : aligner.align(tokens, sourceTokens, fingerprints, sourceFingerprints)) {
                result.add(new MatchPassageEntity(doc.getId(), candidateId, p.queryStart(), p.queryEnd(),
                        p.sourceStart(), p.sourceEnd(), p.matchedWords(), p.type()));
                for (int i = p.queryStart(); i < p.queryEnd(); i++) {
                    copyCovered[i] = true;
                }
            }
        }
        try {
            for (Hit h : paraphraseDetector.detect(doc, tokens, copyCovered)) {
                result.add(new MatchPassageEntity(doc.getId(), h.sourceId(), h.queryStart(), h.queryEnd(),
                        h.sourceStart(), h.sourceEnd(), (int) Math.round(h.similarity() * h.length()),
                        MatchType.PARAPHRASE));
            }
        } catch (RuntimeException e) {
            log.warn("Document {}: paraphrase check failed", doc.getId(), e);
            notes.add("The paraphrase check could not run (" + e.getMessage()
                    + "), so only copied passages are reported.");
        }
        return result;
    }
}

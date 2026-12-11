package com.plagiarismchecker.service;

import com.plagiarismchecker.core.DetectionSettings;
import com.plagiarismchecker.core.fingerprint.Fingerprint;
import com.plagiarismchecker.core.fingerprint.Winnower;
import com.plagiarismchecker.core.match.CandidateSelector;
import com.plagiarismchecker.core.match.CandidateSelector.IndexHit;
import com.plagiarismchecker.core.match.Passage;
import com.plagiarismchecker.core.match.PassageAligner;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The detection pipeline for one document:
 * extract text → tokenise → winnow → find candidates in the index → align passages → store
 * passages and the similarity score → add the document to the corpus index if requested.
 */
@Service
public class CheckService {

    private static final Logger log = LoggerFactory.getLogger(CheckService.class);

    private final DocumentRepository documents;
    private final MatchPassageRepository passages;
    private final FingerprintIndex index;
    private final StorageService storage;
    private final TextExtractor extractor;
    private final ParaphraseDetector paraphraseDetector;
    private final DetectionSettings settings;
    private final TransactionTemplate tx;
    private final Tokenizer tokenizer;
    private final Winnower winnower;
    private final PassageAligner aligner;

    public CheckService(DocumentRepository documents, MatchPassageRepository passages, FingerprintIndex index,
                        StorageService storage, TextExtractor extractor, ParaphraseDetector paraphraseDetector,
                        DetectionSettings settings, TransactionTemplate tx) {
        this.documents = documents;
        this.passages = passages;
        this.index = index;
        this.storage = storage;
        this.extractor = extractor;
        this.paraphraseDetector = paraphraseDetector;
        this.settings = settings;
        this.tx = tx;
        this.tokenizer = new Tokenizer(settings.stemming());
        this.winnower = new Winnower(settings.shingleSize(), settings.windowSize());
        this.aligner = new PassageAligner(settings);
    }

    public Tokenizer tokenizer() {
        return tokenizer;
    }

    public void process(long documentId) {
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

            List<MatchPassageEntity> found = new ArrayList<>();
            if (doc.isCheckRequested()) {
                found = findMatches(doc, tokens, fingerprints);
            }
            List<MatchPassageEntity> toSave = found;
            tx.executeWithoutResult(status -> {
                passages.deleteByDocumentId(doc.getId());
                passages.saveAll(toSave);
                index.remove(doc.getId());
                if (doc.isInCorpus()) {
                    index.add(doc.getId(), fingerprints);
                }
                if (doc.isCheckRequested()) {
                    List<SourcePassage> sp = toSave.stream().map(p -> new SourcePassage(
                            p.getSourceDocumentId(), p.getQueryStart(), p.getQueryEnd(), p.getMatchType())).toList();
                    doc.setSimilarityPercent(SimilarityCalculator.compute(tokens.size(), null, sp,
                            settings.minPassageWords()).similarityPercent());
                }
                doc.setStatus(DocumentStatus.DONE);
                doc.setErrorMessage(null);
                doc.setCompletedAt(Instant.now());
                documents.save(doc);
            });
            if (doc.isInCorpus()) {
                paraphraseDetector.index(doc, tokens);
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

    private List<MatchPassageEntity> findMatches(Document doc, List<Token> tokens, List<Fingerprint> fingerprints) {
        List<IndexHit> hits = index.lookup(fingerprints, doc.getId());
        long corpusSize = documents.countByInCorpusTrueAndStatus(DocumentStatus.DONE);
        List<Long> candidates = CandidateSelector.select(hits, corpusSize, settings.commonFingerprintRatio(),
                settings.commonFingerprintMinCorpus(), settings.minSharedFingerprints(), settings.maxCandidates());

        List<MatchPassageEntity> result = new ArrayList<>();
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
            }
        }
        for (SourcePassage p : paraphraseDetector.detect(doc, tokens)) {
            result.add(new MatchPassageEntity(doc.getId(), p.sourceId(), p.queryStart(), p.queryEnd(),
                    0, 0, 0, p.type()));
        }
        return result;
    }
}

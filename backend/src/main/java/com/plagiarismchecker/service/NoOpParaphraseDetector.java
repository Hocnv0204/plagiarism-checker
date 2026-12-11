package com.plagiarismchecker.service;

import com.plagiarismchecker.core.report.SourcePassage;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.domain.Document;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Phase 1 default: paraphrase detection is off, only verbatim and lightly edited copying is reported.
 * TODO(phase 2): add EmbeddingParaphraseDetector, enabled by app.paraphrase.enabled=true.
 */
@Service
public class NoOpParaphraseDetector implements ParaphraseDetector {

    @Override
    public List<SourcePassage> detect(Document document, List<Token> tokens) {
        return List.of();
    }

    @Override
    public void index(Document document, List<Token> tokens) {
        // nothing to store yet
    }
}

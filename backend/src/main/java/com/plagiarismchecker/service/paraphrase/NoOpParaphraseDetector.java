package com.plagiarismchecker.service.paraphrase;

import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.Hit;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.domain.Document;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.List;

/** Used when paraphrase detection is off ({@code app.paraphrase.enabled=false}). */
@Service
@ConditionalOnProperty(name = "app.paraphrase.enabled", havingValue = "false", matchIfMissing = true)
public class NoOpParaphraseDetector implements ParaphraseDetector {

    @Override
    public List<Hit> detect(Document document, List<Token> tokens, boolean[] copyCovered) {
        return List.of();
    }

    @Override
    public void index(Document document, List<Token> tokens) {
    }

    @Override
    public void remove(long documentId) {
    }
}

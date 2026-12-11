package com.plagiarismchecker.service.paraphrase;

import com.plagiarismchecker.core.paraphrase.ParaphraseMatcher.Hit;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.domain.Document;

import java.util.List;

/**
 * Step 6: catch paraphrase by comparing sentence embeddings. Enabled with
 * {@code app.paraphrase.enabled=true}; otherwise a no-op implementation is used.
 */
public interface ParaphraseDetector {

    /**
     * @param copyCovered per token of {@code document}: already inside a verbatim or minor-edit passage
     */
    List<Hit> detect(Document document, List<Token> tokens, boolean[] copyCovered);

    /** Stores the sentence vectors of a corpus document (replacing any earlier ones). */
    void index(Document document, List<Token> tokens);

    void remove(long documentId);
}

package com.plagiarismchecker.core.match;

import com.plagiarismchecker.core.DetectionSettings;
import com.plagiarismchecker.core.fingerprint.Fingerprint;
import com.plagiarismchecker.core.fingerprint.Winnower;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;

import java.util.List;

/**
 * Finds the words of an essay that repeat the assignment prompt or template (questions, headings,
 * instructions), so the teacher can exclude them. It aligns the essay against the prompt the same way
 * as against a source, but keeps matches from 8 words (the winnowing guarantee) instead of 12, because
 * prompt sentences are often short.
 */
public final class PromptExclusion {

    public static final int MIN_WORDS = 8;

    private PromptExclusion() {
    }

    public static boolean[] tokens(List<Token> tokens, List<Fingerprint> fingerprints, String prompt,
                                   Tokenizer tokenizer, Winnower winnower, DetectionSettings settings) {
        boolean[] excluded = new boolean[tokens.size()];
        if (prompt == null || prompt.isBlank()) {
            return excluded;
        }
        List<Token> promptTokens = tokenizer.tokenize(prompt);
        DetectionSettings loose = new DetectionSettings(settings.shingleSize(), settings.windowSize(),
                settings.maxGap(), Math.min(MIN_WORDS, settings.minPassageWords()), 1, settings.maxCandidates(),
                settings.commonFingerprintRatio(), settings.commonFingerprintMinCorpus(),
                settings.verbatimThreshold(), settings.maxExtensionSkip(), settings.stemming());
        List<Passage> passages = new PassageAligner(loose).align(tokens, promptTokens, fingerprints,
                winnower.fingerprints(promptTokens));
        for (Passage p : passages) {
            for (int i = p.queryStart(); i < p.queryEnd() && i < excluded.length; i++) {
                excluded[i] = true;
            }
        }
        return excluded;
    }
}

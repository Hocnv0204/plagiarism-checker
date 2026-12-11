package com.plagiarismchecker.core.text;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Splits text into sentences (java.text.BreakIterator, English rules) and maps each sentence to the
 * token range it covers. Sentences shorter than {@code minWords} are dropped; very long runs without
 * punctuation (tables, lists) are cut into pieces of at most {@code maxWords}.
 */
public final class SentenceSplitter {

    /** Tokens [tokenStart, tokenEnd) and characters [charStart, charEnd) of one sentence. */
    public record Sentence(int tokenStart, int tokenEnd, int charStart, int charEnd) {

        public int length() {
            return tokenEnd - tokenStart;
        }

        public String text(String source) {
            return source.substring(charStart, charEnd);
        }
    }

    private final int minWords;
    private final int maxWords;

    public SentenceSplitter(int minWords, int maxWords) {
        this.minWords = minWords;
        this.maxWords = maxWords;
    }

    public List<Sentence> split(String text, List<Token> tokens) {
        List<Sentence> result = new ArrayList<>();
        if (text == null || tokens.isEmpty()) {
            return result;
        }
        BreakIterator it = BreakIterator.getSentenceInstance(Locale.ENGLISH);
        it.setText(text);
        int t = 0;
        int start = it.first();
        for (int end = it.next(); end != BreakIterator.DONE; start = end, end = it.next()) {
            while (t < tokens.size() && tokens.get(t).start() < start) {
                t++;
            }
            int first = t;
            while (t < tokens.size() && tokens.get(t).end() <= end) {
                t++;
            }
            for (int from = first; from < t; from += maxWords) {
                int to = Math.min(t, from + maxWords);
                if (to - from >= minWords) {
                    result.add(new Sentence(from, to, tokens.get(from).start(), tokens.get(to - 1).end()));
                }
            }
        }
        return result;
    }
}

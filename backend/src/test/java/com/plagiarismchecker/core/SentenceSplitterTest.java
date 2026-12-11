package com.plagiarismchecker.core;

import com.plagiarismchecker.core.text.SentenceSplitter;
import com.plagiarismchecker.core.text.SentenceSplitter.Sentence;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SentenceSplitterTest {

    private final Tokenizer tokenizer = new Tokenizer(false);

    @Test
    void splitsOnSentenceBoundariesAndDropsShortOnes() {
        String text = "Climate change affects every region of the world today. Yes. "
                + "Rising sea levels threaten coastal cities and their economies.";
        List<Token> tokens = tokenizer.tokenize(text);
        List<Sentence> s = new SentenceSplitter(5, 60).split(text, tokens);

        assertThat(s).hasSize(2);
        assertThat(s.get(0).text(text)).isEqualTo("Climate change affects every region of the world today");
        assertThat(s.get(1).text(text)).startsWith("Rising sea levels");
        assertThat(s.get(1).tokenStart()).isEqualTo(s.get(0).tokenEnd() + 1); // "Yes" skipped
    }

    @Test
    void longSentencesAreCutIntoChunks() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 25; i++) {
            b.append("word").append(i).append(' ');
        }
        String text = b.toString().trim() + ".";
        List<Sentence> s = new SentenceSplitter(5, 10).split(text, tokenizer.tokenize(text));
        assertThat(s).extracting(Sentence::length).containsExactly(10, 10, 5);
    }
}

package com.plagiarismchecker.core;

import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TokenizerTest {

    private final Tokenizer tokenizer = new Tokenizer(false);

    private List<String> terms(String text) {
        return tokenizer.tokenize(text).stream().map(Token::term).toList();
    }

    @Test
    void lowerCasesAndDropsPunctuation() {
        assertThat(terms("Photosynthesis is, in fact, the PROCESS.")).containsExactly(
                "photosynthesis", "is", "in", "fact", "the", "process");
    }

    @Test
    void offsetsPointIntoOriginalText() {
        String text = "  Green plants\tuse light.";
        List<Token> tokens = tokenizer.tokenize(text);
        assertThat(tokens).hasSize(4);
        for (Token t : tokens) {
            assertThat(text.substring(t.start(), t.end()).toLowerCase()).isEqualTo(t.term());
        }
    }

    @Test
    void foldsCyrillicLookAlikes() {
        // "plаnt" with a Cyrillic 'а' and "оrganic" with a Cyrillic 'о'.
        assertThat(terms("plаnt оrganic")).containsExactly("plant", "organic");
    }

    @Test
    void removesZeroWidthCharactersButKeepsOffsets() {
        String text = "plagia​rism works";
        List<Token> tokens = tokenizer.tokenize(text);
        assertThat(tokens).extracting(Token::term).containsExactly("plagiarism", "works");
        assertThat(tokens.get(0).start()).isZero();
        assertThat(tokens.get(0).end()).isEqualTo("plagia​rism".length());
        assertThat(tokens.get(1).start()).isEqualTo(text.indexOf("works"));
    }

    @Test
    void curlyApostropheMatchesStraightOne() {
        assertThat(terms("it’s")).isEqualTo(terms("it's"));
    }

    @Test
    void appliesNfkc() {
        // Full-width letters become ASCII.
        assertThat(terms("Ｗｏｒｄ")).containsExactly("word");
    }

    @Test
    void stemmingIsOptional() {
        assertThat(new Tokenizer(true).tokenize("connected connecting").stream().map(Token::term).toList())
                .containsExactly("connect", "connect");
        assertThat(terms("connected connecting")).containsExactly("connected", "connecting");
    }
}

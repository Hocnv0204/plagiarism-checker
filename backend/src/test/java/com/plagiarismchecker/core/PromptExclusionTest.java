package com.plagiarismchecker.core;

import com.plagiarismchecker.core.fingerprint.Winnower;
import com.plagiarismchecker.core.match.PromptExclusion;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PromptExclusionTest {

    private final DetectionSettings settings = DetectionSettings.defaults();
    private final Tokenizer tokenizer = new Tokenizer(false);
    private final Winnower winnower = new Winnower(settings.shingleSize(), settings.windowSize());

    @Test
    void wordsCopiedFromThePromptAreExcluded() {
        String prompt = "Discuss whether governments should invest more in public transport than in building new roads.";
        String essay = "Many people argue that governments should invest more in public transport than in building new"
                + " roads. In my view this is correct because buses carry more people per lane.";
        List<Token> tokens = tokenizer.tokenize(essay);
        boolean[] ex = PromptExclusion.tokens(tokens, winnower.fingerprints(tokens), prompt, tokenizer, winnower,
                settings);

        int excluded = 0;
        for (boolean b : ex) {
            excluded += b ? 1 : 0;
        }
        assertThat(excluded).isGreaterThanOrEqualTo(12);
        int correct = tokens.indexOf(tokens.stream().filter(t -> t.term().equals("correct")).findFirst().orElseThrow());
        assertThat(ex[correct]).isFalse();
        assertThat(ex[0]).isFalse(); // "Many"
    }

    @Test
    void noPromptMeansNothingExcluded() {
        List<Token> tokens = tokenizer.tokenize("Any essay text at all goes here for the test.");
        boolean[] ex = PromptExclusion.tokens(tokens, winnower.fingerprints(tokens), " ", tokenizer, winnower, settings);
        assertThat(ex).containsOnly(false);
    }
}

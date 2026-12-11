package com.plagiarismchecker.core;

import com.plagiarismchecker.core.search.RareSentenceSelector;
import com.plagiarismchecker.core.search.RareSentenceSelector.Scored;
import com.plagiarismchecker.core.text.SentenceSplitter;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RareSentenceSelectorTest {

    @Test
    void queryCountStaysBetweenTenAndTwenty() {
        assertThat(RareSentenceSelector.queryCount(4)).isEqualTo(4);
        assertThat(RareSentenceSelector.queryCount(40)).isEqualTo(10);
        assertThat(RareSentenceSelector.queryCount(150)).isEqualTo(15);
        assertThat(RareSentenceSelector.queryCount(900)).isEqualTo(20);
    }

    @Test
    void picksSentencesWithRareWordsAndKeepsTextOrder() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            b.append("The students said that the class was good and the work was fine. ");
        }
        b.insert(0, "Mitochondrial haplogroups reveal ancient Polynesian seafaring migrations across oceans. ");
        b.append("Stochastic gradient descent optimises convex loss surfaces efficiently. ");
        String text = b.toString();
        List<Token> tokens = new Tokenizer(false).tokenize(text);
        var sentences = new SentenceSplitter(8, 60).split(text, tokens);
        Set<String> common = Set.of("the", "students", "said", "that", "class", "was", "good", "and", "work", "fine");

        List<Scored> picked = new RareSentenceSelector(8).select(sentences, tokens,
                term -> common.contains(term) ? 1000 : 0, 1000);

        assertThat(picked).hasSize(10);
        assertThat(picked.get(0).sentence().text(text)).startsWith("Mitochondrial");
        assertThat(picked.get(picked.size() - 1).sentence().text(text)).startsWith("Stochastic");
    }
}

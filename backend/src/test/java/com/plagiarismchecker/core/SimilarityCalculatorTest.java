package com.plagiarismchecker.core;

import com.plagiarismchecker.core.match.MatchType;
import com.plagiarismchecker.core.report.SimilarityCalculator;
import com.plagiarismchecker.core.report.SimilarityCalculator.Coverage;
import com.plagiarismchecker.core.report.SourcePassage;
import com.plagiarismchecker.core.text.ExclusionZones;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SimilarityCalculatorTest {

    @Test
    void designExampleGives86Percent() {
        Coverage c = SimilarityCalculator.compute(22, null,
                List.of(new SourcePassage(1, 3, 22, MatchType.MINOR_EDIT)), 12);
        assertThat(c.coveredWords()).isEqualTo(19);
        assertThat(c.similarityPercent()).isCloseTo(86.36, within(0.01));
        assertThat(c.copyPercent()).isEqualTo(c.similarityPercent());
        assertThat(c.paraphrasePercent()).isZero();
    }

    @Test
    void overlappingSourcesCountEachWordOnceAndSumToTotal() {
        List<SourcePassage> passages = List.of(
                new SourcePassage(1, 0, 40, MatchType.VERBATIM),
                new SourcePassage(2, 30, 50, MatchType.MINOR_EDIT),
                new SourcePassage(3, 70, 80, MatchType.PARAPHRASE));
        Coverage c = SimilarityCalculator.compute(100, null, passages, 0);

        assertThat(c.coveredWords()).isEqualTo(60);
        assertThat(c.wordsBySource()).containsEntry(1L, 40).containsEntry(2L, 10).containsEntry(3L, 10);
        double sum = c.sourcePercent(1) + c.sourcePercent(2) + c.sourcePercent(3);
        assertThat(sum).isCloseTo(c.similarityPercent(), within(1e-9));
        assertThat(c.copyPercent()).isEqualTo(50.0);
        assertThat(c.paraphrasePercent()).isEqualTo(10.0);
    }

    @Test
    void minWordsFilterDropsShortPassages() {
        Coverage c = SimilarityCalculator.compute(100, null,
                List.of(new SourcePassage(1, 0, 10, MatchType.VERBATIM)), 12);
        assertThat(c.coveredWords()).isZero();
    }

    @Test
    void excludedWordsLeaveTheDenominator() {
        boolean[] excluded = new boolean[100];
        for (int i = 0; i < 50; i++) {
            excluded[i] = true;
        }
        Coverage c = SimilarityCalculator.compute(100, excluded,
                List.of(new SourcePassage(1, 40, 60, MatchType.VERBATIM)), 0);
        assertThat(c.countedWords()).isEqualTo(50);
        assertThat(c.coveredWords()).isEqualTo(10);
        assertThat(c.similarityPercent()).isEqualTo(20.0);
    }

    @Test
    void detectsQuotesAndReferenceList() {
        String text = "As Smith wrote, \"knowledge is power\" in many ways.\n\nReferences\nSmith, J. (2020). Power.";
        List<Token> tokens = new Tokenizer(false).tokenize(text);
        boolean[] quotes = ExclusionZones.excludedTokens(text, tokens, true, false);
        boolean[] refs = ExclusionZones.excludedTokens(text, tokens, false, true);

        List<String> quoted = new java.util.ArrayList<>();
        List<String> references = new java.util.ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            if (quotes[i]) {
                quoted.add(tokens.get(i).term());
            }
            if (refs[i]) {
                references.add(tokens.get(i).term());
            }
        }
        assertThat(quoted).containsExactly("knowledge", "is", "power");
        assertThat(references).startsWith("references", "smith").contains("power");
    }

    @Test
    void eachWordIsCountedUnderOneLabelAndLabelsSumToTheTotal() {
        List<SourcePassage> passages = List.of(
                new SourcePassage(1, 0, 30, MatchType.VERBATIM),
                new SourcePassage(2, 20, 45, MatchType.MINOR_EDIT),   // 20..30 already verbatim from the longer passage
                new SourcePassage(3, 60, 80, MatchType.PARAPHRASE));
        Coverage c = SimilarityCalculator.compute(100, null, passages, 0);
        assertThat(c.verbatimWords()).isEqualTo(30);
        assertThat(c.minorEditWords()).isEqualTo(15);
        assertThat(c.paraphraseWords()).isEqualTo(20);
        assertThat(c.verbatimPercent() + c.minorEditPercent() + c.paraphrasePercent())
                .isCloseTo(c.similarityPercent(), within(1e-9));
        assertThat(c.copyPercent()).isEqualTo(45.0);
    }
}

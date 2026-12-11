package com.plagiarismchecker.core;

import com.plagiarismchecker.core.fingerprint.Fingerprint;
import com.plagiarismchecker.core.fingerprint.Winnower;
import com.plagiarismchecker.core.match.MatchType;
import com.plagiarismchecker.core.match.Passage;
import com.plagiarismchecker.core.match.PassageAligner;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.core.text.Tokenizer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PassageAlignerTest {

    private final DetectionSettings settings = DetectionSettings.defaults();
    private final Tokenizer tokenizer = new Tokenizer(false);
    private final Winnower winnower = new Winnower(settings.shingleSize(), settings.windowSize());
    private final PassageAligner aligner = new PassageAligner(settings);

    private List<Passage> align(String query, String source) {
        List<Token> q = tokenizer.tokenize(query);
        List<Token> s = tokenizer.tokenize(source);
        List<Fingerprint> qf = winnower.fingerprints(q);
        List<Fingerprint> sf = winnower.fingerprints(s);
        return aligner.align(q, s, qf, sf);
    }

    @Test
    void designDocumentExample() {
        String source = "Photosynthesis is the process by which green plants use light energy to make "
                + "organic compounds from carbon dioxide and water.";
        String query = "In my view, photosynthesis is the process by which green plants use light energy "
                + "to produce organic compounds from CO2 and water.";
        assertThat(tokenizer.tokenize(source)).hasSize(20);
        assertThat(tokenizer.tokenize(query)).hasSize(22);

        List<Passage> passages = align(query, source);

        assertThat(passages).hasSize(1);
        Passage p = passages.get(0);
        assertThat(p.queryStart()).isEqualTo(3);   // "in my view" is not covered
        assertThat(p.queryEnd()).isEqualTo(22);    // through "water"
        assertThat(p.queryLength()).isEqualTo(19);
        assertThat(p.matchedWords()).isEqualTo(17);
        assertThat(p.type()).isEqualTo(MatchType.MINOR_EDIT);
    }

    @Test
    void verbatimCopyInsideOtherText() {
        String copied = "The industrial revolution transformed the economies of Europe by moving production "
                + "from small workshops into large factories powered by steam engines and coal.";
        String source = "Historians still debate its causes. " + copied + " Cities grew quickly as a result.";
        String query = "My essay starts with an original sentence about something else entirely. " + copied
                + " Then it ends with my own conclusion.";

        List<Passage> passages = align(query, source);

        assertThat(passages).hasSize(1);
        Passage p = passages.get(0);
        assertThat(p.type()).isEqualTo(MatchType.VERBATIM);
        assertThat(p.queryLength()).isEqualTo(tokenizer.tokenize(copied).size());
        assertThat(p.matchRatio()).isEqualTo(1.0);
    }

    @Test
    void shortAccidentalOverlapIsDropped() {
        String source = "Many people agree that in the end of the day the results matter most for everyone.";
        String query = "I think that in the end of the day nothing else is as important as kindness.";
        assertThat(align(query, source)).isEmpty();
    }

    @Test
    void insertedWordsKeepOnePassage() {
        String source = "Social media platforms allow young people to stay connected with friends and family "
                + "members who live far away, but they can also expose them to harmful content and constant "
                + "comparison with others online.";
        String query = "Social media platforms really allow young people to easily stay connected with their "
                + "friends and family members who live very far away, but they can also expose them to "
                + "harmful content and constant comparison with others online.";

        List<Passage> passages = align(query, source);

        assertThat(passages).hasSize(1);
        assertThat(passages.get(0).queryLength()).isEqualTo(tokenizer.tokenize(query).size());
        assertThat(passages.get(0).type()).isEqualTo(MatchType.MINOR_EDIT);
    }

    @Test
    void unrelatedTextsDoNotMatch() {
        String source = "Volcanoes form where tectonic plates diverge or converge and magma reaches the surface.";
        String query = "Bread rises because yeast ferments sugars and releases carbon dioxide into the dough.";
        assertThat(align(query, source)).isEmpty();
    }
}

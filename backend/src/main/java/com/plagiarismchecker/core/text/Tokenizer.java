package com.plagiarismchecker.core.text;

import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.charfilter.MappingCharFilter;
import org.apache.lucene.analysis.charfilter.NormalizeCharMap;
import org.apache.lucene.analysis.core.LowerCaseFilter;
import org.apache.lucene.analysis.en.PorterStemFilter;
import org.apache.lucene.analysis.standard.StandardTokenizer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.apache.lucene.analysis.tokenattributes.OffsetAttribute;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Splits English text into words with Lucene's StandardTokenizer (Unicode word boundaries) and
 * normalises each word for matching. Character offsets always point into the original text so the
 * report can highlight exactly what the student wrote.
 *
 * <p>Normalisation: common evasion tricks are undone first (Cyrillic/Greek look-alike letters,
 * zero-width characters, curly quotes), then each word is lower-cased and NFKC-normalised.
 * Stop words are kept on purpose: their order is what makes a sentence distinctive.
 */
public final class Tokenizer {

    private static final NormalizeCharMap CHAR_MAP = buildCharMap();

    private final boolean stemming;

    public Tokenizer(boolean stemming) {
        this.stemming = stemming;
    }

    public List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return tokens;
        }
        StandardTokenizer source = new StandardTokenizer();
        source.setReader(new MappingCharFilter(CHAR_MAP, new StringReader(text)));
        TokenStream stream = new LowerCaseFilter(source);
        if (stemming) {
            stream = new PorterStemFilter(stream);
        }
        CharTermAttribute term = stream.addAttribute(CharTermAttribute.class);
        OffsetAttribute offset = stream.addAttribute(OffsetAttribute.class);
        try (TokenStream ts = stream) {
            ts.reset();
            while (ts.incrementToken()) {
                String normalised = Normalizer.normalize(term.toString(), Normalizer.Form.NFKC)
                        .toLowerCase(Locale.ROOT);
                if (!normalised.isBlank()) {
                    tokens.add(new Token(normalised, offset.startOffset(), offset.endOffset()));
                }
            }
            ts.end();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return tokens;
    }

    private static NormalizeCharMap buildCharMap() {
        NormalizeCharMap.Builder b = new NormalizeCharMap.Builder();
        // Zero-width and invisible characters used to break words apart.
        for (String zw : new String[]{"\u200B", "\u200C", "\u200D", "\u2060", "\uFEFF", "\u00AD"}) {
            b.add(zw, "");
        }
        // Curly quotes and apostrophes.
        b.add("\u2018", "'");
        b.add("\u2019", "'");
        b.add("\u201C", "\"");
        b.add("\u201D", "\"");
        // Cyrillic and Greek letters that look like Latin ones.
        String[][] homoglyphs = {
                {"а", "a"}, {"е", "e"}, {"о", "o"}, {"р", "p"}, {"с", "c"}, {"у", "y"}, {"х", "x"},
                {"і", "i"}, {"ѕ", "s"}, {"ј", "j"}, {"ԁ", "d"}, {"ӏ", "l"}, {"һ", "h"}, {"ԛ", "q"}, {"ԝ", "w"},
                {"А", "A"}, {"В", "B"}, {"Е", "E"}, {"К", "K"}, {"М", "M"}, {"Н", "H"}, {"О", "O"},
                {"Р", "P"}, {"С", "C"}, {"Т", "T"}, {"Х", "X"}, {"І", "I"}, {"Ѕ", "S"}, {"Ј", "J"},
                {"ο", "o"}, {"ν", "v"}, {"Α", "A"}, {"Β", "B"}, {"Ε", "E"}, {"Ζ", "Z"}, {"Η", "H"},
                {"Ι", "I"}, {"Κ", "K"}, {"Μ", "M"}, {"Ν", "N"}, {"Ο", "O"}, {"Ρ", "P"}, {"Τ", "T"},
                {"Υ", "Y"}, {"Χ", "X"},
        };
        for (String[] pair : homoglyphs) {
            b.add(pair[0], pair[1]);
        }
        return b.build();
    }
}

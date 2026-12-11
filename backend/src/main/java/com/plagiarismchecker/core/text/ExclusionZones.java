package com.plagiarismchecker.core.text;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the regions a teacher may exclude from the similarity score: quoted passages and the
 * reference list at the end of the essay.
 */
public final class ExclusionZones {

    private static final Pattern QUOTED = Pattern.compile("\"[^\"\\n]{1,2000}\"|“[^”]{1,2000}”");
    private static final Pattern REFERENCES_HEADING = Pattern.compile(
            "(?im)^[ \\t]*(references|bibliography|works cited|reference list|sources)[ \\t]*:?[ \\t]*$");

    private ExclusionZones() {
    }

    /** Character ranges [start, end) of quoted passages, including the quote marks. */
    public static List<int[]> quotes(String text) {
        List<int[]> zones = new ArrayList<>();
        Matcher m = QUOTED.matcher(text);
        while (m.find()) {
            zones.add(new int[]{m.start(), m.end()});
        }
        return zones;
    }

    /** Character offset where the reference list starts, or -1 if there is none. */
    public static int referencesStart(String text) {
        Matcher m = REFERENCES_HEADING.matcher(text);
        int start = -1;
        while (m.find()) {
            start = m.start();
        }
        return start;
    }

    /** Marks each token that falls inside an excluded region. */
    public static boolean[] excludedTokens(String text, List<Token> tokens, boolean excludeQuotes,
                                           boolean excludeReferences) {
        boolean[] excluded = new boolean[tokens.size()];
        if (excludeQuotes) {
            for (int[] zone : quotes(text)) {
                for (int i = 0; i < tokens.size(); i++) {
                    Token t = tokens.get(i);
                    if (t.start() >= zone[0] && t.end() <= zone[1]) {
                        excluded[i] = true;
                    }
                }
            }
        }
        if (excludeReferences) {
            int refStart = referencesStart(text);
            if (refStart >= 0) {
                for (int i = 0; i < tokens.size(); i++) {
                    if (tokens.get(i).start() >= refStart) {
                        excluded[i] = true;
                    }
                }
            }
        }
        return excluded;
    }
}

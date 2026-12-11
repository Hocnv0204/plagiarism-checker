package com.plagiarismchecker.core.wiki;

import java.util.regex.Pattern;

/**
 * Turns MediaWiki markup into plain prose, good enough for plagiarism matching: templates, tables,
 * references, files and categories are dropped, links keep their visible text, bold and italic marks
 * and headings lose their markup. It is not a full wikitext parser.
 */
public final class WikitextCleaner {

    private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern REF = Pattern.compile("(?is)<ref[^>/]*/>|<ref[^>]*>.*?</ref>");
    private static final Pattern BLOCK_TAGS = Pattern.compile(
            "(?is)<(gallery|math|syntaxhighlight|source|pre|code|timeline|score|imagemap)[^>]*>.*?</\\1>");
    private static final Pattern TAG = Pattern.compile("(?s)</?[a-zA-Z][^>]*>");
    private static final Pattern FILE_LINK = Pattern.compile(
            "(?i)\\[\\[(file|image|category|media):[^\\[\\]]*(\\[\\[[^\\]]*]][^\\[\\]]*)*]]");
    private static final Pattern PIPED_LINK = Pattern.compile("\\[\\[[^\\[\\]|]*\\|([^\\[\\]]*)]]");
    private static final Pattern LINK = Pattern.compile("\\[\\[([^\\[\\]]*)]]");
    private static final Pattern EXT_LINK_LABEL = Pattern.compile("\\[(?:https?:)?//[^\\s\\]]+\\s+([^\\]]*)]");
    private static final Pattern EXT_LINK = Pattern.compile("\\[(?:https?:)?//[^\\]]*]");
    private static final Pattern HEADING = Pattern.compile("(?m)^=+\\s*(.*?)\\s*=+\\s*$");
    private static final Pattern EMPHASIS = Pattern.compile("'{2,5}");
    private static final Pattern LIST_MARK = Pattern.compile("(?m)^[*#:;]+\\s*");
    private static final Pattern SPACES = Pattern.compile("[ \\t]+");
    private static final Pattern BLANK_LINES = Pattern.compile("\\n{3,}");

    private WikitextCleaner() {
    }

    public static String clean(String wikitext) {
        if (wikitext == null) {
            return "";
        }
        String s = COMMENT.matcher(wikitext).replaceAll("");
        s = REF.matcher(s).replaceAll("");
        s = BLOCK_TAGS.matcher(s).replaceAll("");
        s = removeNested(s, "{{", "}}");
        s = removeNested(s, "{|", "|}");
        s = FILE_LINK.matcher(s).replaceAll("");
        s = PIPED_LINK.matcher(s).replaceAll("$1");
        s = LINK.matcher(s).replaceAll("$1");
        s = EXT_LINK_LABEL.matcher(s).replaceAll("$1");
        s = EXT_LINK.matcher(s).replaceAll("");
        s = TAG.matcher(s).replaceAll("");
        s = HEADING.matcher(s).replaceAll("$1");
        s = EMPHASIS.matcher(s).replaceAll("");
        s = LIST_MARK.matcher(s).replaceAll("");
        s = s.replace("&nbsp;", " ").replace("&ndash;", "–").replace("&mdash;", "—").replace("&amp;", "&");
        s = SPACES.matcher(s).replaceAll(" ");
        s = BLANK_LINES.matcher(s).replaceAll("\n\n");
        return s.strip();
    }

    /** Removes balanced, possibly nested blocks such as {{templates}} and {| tables |}. */
    static String removeNested(String s, String open, String close) {
        StringBuilder out = new StringBuilder(s.length());
        int depth = 0;
        int i = 0;
        while (i < s.length()) {
            if (s.startsWith(open, i)) {
                depth++;
                i += open.length();
            } else if (depth > 0 && s.startsWith(close, i)) {
                depth--;
                i += close.length();
            } else {
                if (depth == 0) {
                    out.append(s.charAt(i));
                }
                i++;
            }
        }
        return out.toString();
    }
}

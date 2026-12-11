package com.plagiarismchecker.core;

import com.plagiarismchecker.core.wiki.WikipediaDumpReader;
import com.plagiarismchecker.core.wiki.WikipediaDumpReader.Article;
import com.plagiarismchecker.core.wiki.WikitextCleaner;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Uses a small hand-written dump in the MediaWiki export format; no download needed. */
class WikipediaTest {

    static final String DUMP = """
            <mediawiki xmlns="http://www.mediawiki.org/xml/export-0.11/">
              <siteinfo><sitename>Wikipedia</sitename></siteinfo>
              <page>
                <title>Photosynthesis</title><ns>0</ns><id>24544</id>
                <revision><id>1</id><text xml:space="preserve">{{Short description|Biological process}}
            {{Infobox process|name=Photosynthesis|image=Leaf.png}}
            '''Photosynthesis''' is a process used by [[plant]]s and other [[organism|organisms]] to convert
            [[light energy]] into [[chemical energy]].&lt;ref&gt;{{cite book|title=Biology}}&lt;/ref&gt;
            == Overview ==
            * Most plants use [[chlorophyll]].
            [[File:Leaf.png|thumb|A leaf]]
            {| class="wikitable"
            | cell || cell
            |}
            See [https://example.org the site] for more.&lt;!-- hidden --&gt;
            [[Category:Biology]]</text></revision>
              </page>
              <page>
                <title>Photosynthesise</title><ns>0</ns><id>2</id><redirect title="Photosynthesis" />
                <revision><id>2</id><text>#REDIRECT [[Photosynthesis]]</text></revision>
              </page>
              <page>
                <title>Talk:Photosynthesis</title><ns>1</ns><id>3</id>
                <revision><id>3</id><text>Discussion about the article.</text></revision>
              </page>
              <page>
                <title>Cell biology</title><ns>0</ns><id>4</id>
                <revision><id>4</id><text>'''Cell biology''' studies [[cell (biology)|cells]].</text></revision>
              </page>
            </mediawiki>
            """;

    @Test
    void cleanerKeepsProseAndDropsMarkup() {
        String text = WikitextCleaner.clean("{{Infobox|a={{nested|x}}}}'''Bold''' and ''italic'' [[Target|label]]"
                + " [[Plain link]] [https://x.org shown text].<ref name=\"a\">cite</ref><ref name=\"b\"/>\n"
                + "== Heading ==\n* item\n[[Category:Foo]]");
        assertThat(text).contains("Bold and italic label Plain link shown text.");
        assertThat(text).contains("Heading").contains("item");
        assertThat(text).doesNotContain("{{", "[[", "]]", "'''", "cite", "Category", "Infobox", "https://");
    }

    @Test
    void readerSkipsRedirectsAndOtherNamespaces() throws Exception {
        List<Article> articles = new ArrayList<>();
        long read = WikipediaDumpReader.read(new ByteArrayInputStream(DUMP.getBytes(StandardCharsets.UTF_8)),
                articles::add);
        assertThat(read).isEqualTo(2);
        assertThat(articles).extracting(Article::title).containsExactly("Photosynthesis", "Cell biology");
        Article first = articles.get(0);
        assertThat(first.url()).isEqualTo("https://en.wikipedia.org/wiki/Photosynthesis");
        assertThat(first.text()).contains("Photosynthesis is a process used by plants and other organisms")
                .contains("Most plants use chlorophyll")
                .doesNotContain("Biological process", "cite book", "wikitable", "hidden", "Category");
        assertThat(articles.get(1).url()).isEqualTo("https://en.wikipedia.org/wiki/Cell_biology");
    }

    @Test
    void readsBzip2AndStopsWhenAsked(@TempDir Path dir) throws Exception {
        Path dump = dir.resolve("sample.xml.bz2");
        try (OutputStream out = new BZip2CompressorOutputStream(Files.newOutputStream(dump))) {
            out.write(DUMP.getBytes(StandardCharsets.UTF_8));
        }
        List<Article> articles = new ArrayList<>();
        WikipediaDumpReader.read(dump, a -> {
            articles.add(a);
            return false;
        });
        assertThat(articles).hasSize(1);
    }
}

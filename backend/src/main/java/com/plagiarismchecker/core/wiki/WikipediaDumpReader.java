package com.plagiarismchecker.core.wiki;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Predicate;

/**
 * Streams articles out of an English Wikipedia XML dump (pages-articles.xml or .xml.bz2) without
 * loading it into memory. Only main-namespace articles (ns 0) are returned; redirects are skipped.
 */
public final class WikipediaDumpReader {

    public record Article(long pageId, String title, String text) {

        public String url() {
            return "https://en.wikipedia.org/wiki/" + title.replace(' ', '_');
        }
    }

    private WikipediaDumpReader() {
    }

    /**
     * Reads articles until the consumer returns false or the dump ends.
     *
     * @return number of articles passed to the consumer
     */
    public static long read(Path dump, Predicate<Article> consumer) throws IOException {
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(dump))) {
            InputStream in = dump.getFileName().toString().endsWith(".bz2")
                    ? new BZip2CompressorInputStream(raw, true) : raw;
            return read(in, consumer);
        }
    }

    public static long read(InputStream in, Predicate<Article> consumer) throws IOException {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        long count = 0;
        try {
            XMLStreamReader r = factory.createXMLStreamReader(in, "UTF-8");
            String title = null;
            String ns = null;
            String id = null;
            String text = null;
            boolean redirect = false;
            int depth = 0;
            int pageDepth = -1;
            while (r.hasNext()) {
                int event = r.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    depth++;
                    String name = r.getLocalName();
                    switch (name) {
                        case "page" -> {
                            pageDepth = depth;
                            title = ns = id = text = null;
                            redirect = false;
                        }
                        case "title" -> title = r.getElementText();
                        case "ns" -> ns = r.getElementText();
                        case "id" -> {
                            String v = r.getElementText();
                            if (id == null && depth == pageDepth + 1) {
                                id = v;
                            }
                        }
                        case "redirect" -> redirect = true;
                        case "text" -> text = r.getElementText();
                        default -> {
                        }
                    }
                    if (r.getEventType() == XMLStreamConstants.END_ELEMENT) {
                        depth--;
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    if ("page".equals(r.getLocalName())) {
                        boolean article = "0".equals(ns) && !redirect && title != null && text != null
                                && !text.regionMatches(true, 0, "#REDIRECT", 0, 9);
                        if (article) {
                            count++;
                            long pageId = id == null ? 0 : Long.parseLong(id.strip());
                            if (!consumer.test(new Article(pageId, title, WikitextCleaner.clean(text)))) {
                                break;
                            }
                        }
                        pageDepth = -1;
                    }
                    depth--;
                }
            }
            r.close();
        } catch (XMLStreamException e) {
            throw new IOException("Could not read the Wikipedia dump: " + e.getMessage(), e);
        }
        return count;
    }
}

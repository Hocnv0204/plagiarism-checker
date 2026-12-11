package com.plagiarismchecker.service.search;

import com.plagiarismchecker.config.AppProperties;
import com.plagiarismchecker.core.search.RareSentenceSelector;
import com.plagiarismchecker.core.search.RareSentenceSelector.Scored;
import com.plagiarismchecker.core.text.SentenceSplitter;
import com.plagiarismchecker.core.text.SentenceSplitter.Sentence;
import com.plagiarismchecker.core.text.Token;
import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.domain.SourceType;
import com.plagiarismchecker.repo.DocumentRepository;
import com.plagiarismchecker.repo.TermStats;
import com.plagiarismchecker.service.search.SourceSearch.SearchResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Step 7 for one document: pick its rarest sentences, search the web for them, fetch the result pages
 * and store each as a corpus document (source type WEB). A page already stored under the same URL is
 * reused instead of fetched again. The caller then indexes the new pages and runs the normal candidate
 * search, so web pages go through the same steps 2 to 6 as any other source.
 */
@Service
public class WebSourceDiscovery {

    private static final Logger log = LoggerFactory.getLogger(WebSourceDiscovery.class);
    private static final int MIN_QUERY_WORDS = 8;
    private static final int MIN_PAGE_WORDS = 50;
    private static final int MAX_TITLE = 480;

    /** {@code newDocumentIds} still have to be processed (indexed) by the caller. */
    public record Discovery(List<SearchResult> results, List<Long> newDocumentIds, int reused) {
    }

    private final SourceSearch search;
    private final PageFetcher fetcher;
    private final DocumentRepository documents;
    private final TermStats termStats;
    private final SentenceSplitter splitter = new SentenceSplitter(MIN_QUERY_WORDS, 60);
    private final RareSentenceSelector selector = new RareSentenceSelector(MIN_QUERY_WORDS);
    private final int maxPages;

    public WebSourceDiscovery(SourceSearch search, PageFetcher fetcher, DocumentRepository documents,
                              TermStats termStats, AppProperties properties) {
        this.search = search;
        this.fetcher = fetcher;
        this.documents = documents;
        this.termStats = termStats;
        this.maxPages = properties.webSearch().maxPages();
    }

    public boolean enabled() {
        return search.enabled();
    }

    public List<String> queries(String text, List<Token> tokens) {
        List<Sentence> sentences = splitter.split(text, tokens);
        Map<String, Integer> df = termStats.documentFrequencies(tokens.stream().map(Token::term).toList());
        long corpus = documents.countByInCorpusTrueAndStatus(DocumentStatus.DONE);
        List<Scored> picked = selector.select(sentences, tokens, t -> df.getOrDefault(t, 0), corpus);
        return picked.stream().map(s -> s.sentence().text(text).replaceAll("\\s+", " ").strip()).toList();
    }

    public Discovery discover(Document doc, List<Token> tokens) {
        if (!search.enabled()) {
            return new Discovery(List.of(), List.of(), 0);
        }
        List<String> queries = queries(doc.getText(), tokens);
        List<SearchResult> results = search.search(queries);
        log.info("Document {}: {} web queries via {}, {} results", doc.getId(), queries.size(), search.name(),
                results.size());
        List<Long> created = new ArrayList<>();
        int reused = 0;
        for (SearchResult r : results) {
            if (created.size() + reused >= maxPages) {
                break;
            }
            if (documents.findByUrl(r.url()).isPresent()) {
                reused++;
                continue;
            }
            Optional<PageFetcher.FetchedPage> page = fetcher.fetch(r.url());
            if (page.isEmpty() || page.get().text().split("\\s+").length < MIN_PAGE_WORDS) {
                continue;
            }
            Document source = new Document();
            String title = r.title() == null || r.title().isBlank() ? r.url() : r.title().strip();
            source.setTitle(title.length() > MAX_TITLE ? title.substring(0, MAX_TITLE) + "…" : title);
            source.setUrl(r.url());
            source.setSourceType(SourceType.WEB);
            source.setContentType("text/html");
            source.setText(page.get().text());
            source.setInCorpus(true);
            source.setCheckRequested(false);
            try {
                created.add(documents.save(source).getId());
            } catch (DataIntegrityViolationException e) {
                reused++; // stored meanwhile by another check
            }
        }
        return new Discovery(results, created, reused);
    }
}

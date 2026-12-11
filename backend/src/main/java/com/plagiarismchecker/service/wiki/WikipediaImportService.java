package com.plagiarismchecker.service.wiki;

import com.plagiarismchecker.core.wiki.WikipediaDumpReader;
import com.plagiarismchecker.core.wiki.WikipediaDumpReader.Article;
import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.SourceType;
import com.plagiarismchecker.repo.DocumentRepository;
import com.plagiarismchecker.service.CheckService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Adds English Wikipedia articles to the corpus from a dump file
 * (enwiki-latest-pages-articles.xml.bz2 from dumps.wikimedia.org). Each article becomes a corpus
 * document of type WIKIPEDIA, indexed like any other source. Articles already imported (same URL) are
 * skipped, so an import can be stopped and resumed.
 */
@Service
public class WikipediaImportService {

    private static final Logger log = LoggerFactory.getLogger(WikipediaImportService.class);
    private static final int MIN_WORDS = 50;
    private static final int MAX_TITLE = 480;

    public record ImportResult(long read, long imported, long skipped) {
    }

    private final DocumentRepository documents;
    private final CheckService checkService;

    public WikipediaImportService(DocumentRepository documents, CheckService checkService) {
        this.documents = documents;
        this.checkService = checkService;
    }

    /**
     * @param limit      stop after importing this many articles (0 = no limit)
     * @param embeddings also store sentence vectors for paraphrase search (slow on CPU for large imports)
     */
    public ImportResult importDump(Path dump, long limit, boolean embeddings) throws IOException {
        long[] imported = {0};
        long[] skipped = {0};
        long read = WikipediaDumpReader.read(dump, article -> {
            if (importArticle(article, embeddings)) {
                imported[0]++;
                if (imported[0] % 1000 == 0) {
                    log.info("Wikipedia import: {} articles imported", imported[0]);
                }
            } else {
                skipped[0]++;
            }
            return limit <= 0 || imported[0] < limit;
        });
        log.info("Wikipedia import finished: {} read, {} imported, {} skipped", read, imported[0], skipped[0]);
        return new ImportResult(read, imported[0], skipped[0]);
    }

    private boolean importArticle(Article article, boolean embeddings) {
        String url = article.url();
        if (article.text().split("\\s+").length < MIN_WORDS || url.length() > 2000
                || documents.findByUrl(url).isPresent()) {
            return false;
        }
        Document doc = new Document();
        doc.setTitle(article.title().length() > MAX_TITLE ? article.title().substring(0, MAX_TITLE) : article.title());
        doc.setUrl(url);
        doc.setSourceType(SourceType.WIKIPEDIA);
        doc.setContentType("text/plain");
        doc.setText(article.text());
        doc.setInCorpus(true);
        doc.setCheckRequested(false);
        long id = documents.save(doc).getId();
        checkService.process(id, embeddings);
        return true;
    }
}

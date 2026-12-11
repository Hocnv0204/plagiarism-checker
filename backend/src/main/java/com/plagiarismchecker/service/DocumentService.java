package com.plagiarismchecker.service;

import com.plagiarismchecker.core.text.Tokenizer;
import com.plagiarismchecker.domain.SourceType;
import com.plagiarismchecker.repo.TermStats;
import com.plagiarismchecker.service.queue.CheckJobQueue;
import java.util.HashSet;
import java.util.Set;

import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.repo.DocumentRepository;
import com.plagiarismchecker.repo.FingerprintIndex;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class DocumentService {

    private final DocumentRepository documents;
    private final StorageService storage;
    private final FingerprintIndex index;
    private final CheckJobQueue queue;
    private final TermStats termStats;
    private final Tokenizer tokenizer;

    public DocumentService(DocumentRepository documents, StorageService storage, FingerprintIndex index,
                           CheckJobQueue queue, TermStats termStats, CheckService checkService) {
        this.documents = documents;
        this.storage = storage;
        this.index = index;
        this.queue = queue;
        this.termStats = termStats;
        this.tokenizer = checkService.tokenizer();
    }

    /**
     * @param check       compare the document against the corpus
     * @param addToCorpus let later documents be compared against it
     * @param promptText  assignment prompt or template whose wording can be excluded from the report
     * @param webSearch   also search the web for sources (needs a provider configured on the server)
     */
    public record Options(boolean check, boolean addToCorpus, String promptText, boolean webSearch) {
    }

    /** Stores an uploaded file and queues it. */
    public Document createFromFile(String title, String filename, String contentType, byte[] content,
                                   Options options) {
        Document doc = new Document();
        doc.setTitle(title == null || title.isBlank() ? filename : title.strip());
        doc.setOriginalFilename(filename);
        doc.setContentType(contentType);
        doc.setStoragePath(storage.save(content, filename));
        return queueNew(doc, options);
    }

    /** Stores pasted text and queues it (the teacher's "quick check" without an assignment). */
    public Document createFromText(String title, String text, Options options) {
        Document doc = new Document();
        doc.setTitle(title == null || title.isBlank() ? "Pasted text" : title.strip());
        doc.setContentType("text/plain");
        doc.setText(text);
        return queueNew(doc, options);
    }

    private Document queueNew(Document doc, Options options) {
        doc.setCheckRequested(options.check());
        doc.setInCorpus(options.addToCorpus());
        doc.setWebSearch(options.webSearch());
        doc.setPromptText(options.promptText() == null || options.promptText().isBlank() ? null
                : options.promptText().strip());
        Document saved = documents.save(doc);
        queue.submit(saved.getId());
        return saved;
    }

    public List<Document> recent(int limit) {
        return documents.findBySourceTypeOrderByIdDesc(SourceType.SUBMISSION,
                PageRequest.of(0, Math.max(1, Math.min(limit, 200))));
    }

    public Optional<Document> find(long id) {
        return documents.findById(id);
    }

    /** Removes a document, its file and its fingerprints (right to erasure). */
    @Transactional
    public boolean delete(long id) {
        Optional<Document> doc = documents.findById(id);
        if (doc.isEmpty()) {
            return false;
        }
        if (index.remove(id) > 0 && doc.get().getText() != null) {
            Set<String> terms = new HashSet<>();
            tokenizer.tokenize(doc.get().getText()).forEach(t -> terms.add(t.term()));
            termStats.add(terms, -1);
        }
        documents.delete(doc.get());
        storage.delete(doc.get().getStoragePath());
        return true;
    }
}

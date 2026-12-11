package com.plagiarismchecker.service;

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

    public DocumentService(DocumentRepository documents, StorageService storage, FingerprintIndex index,
                           CheckJobQueue queue) {
        this.documents = documents;
        this.storage = storage;
        this.index = index;
        this.queue = queue;
    }

    /** Stores an uploaded file and queues it. */
    public Document createFromFile(String title, String filename, String contentType, byte[] content,
                                   boolean check, boolean addToCorpus) {
        Document doc = new Document();
        doc.setTitle(title == null || title.isBlank() ? filename : title.strip());
        doc.setOriginalFilename(filename);
        doc.setContentType(contentType);
        doc.setStoragePath(storage.save(content, filename));
        doc.setCheckRequested(check);
        doc.setInCorpus(addToCorpus);
        return queueNew(doc);
    }

    /** Stores pasted text and queues it (the teacher's "quick check" without an assignment). */
    public Document createFromText(String title, String text, boolean check, boolean addToCorpus) {
        Document doc = new Document();
        doc.setTitle(title == null || title.isBlank() ? "Pasted text" : title.strip());
        doc.setContentType("text/plain");
        doc.setText(text);
        doc.setCheckRequested(check);
        doc.setInCorpus(addToCorpus);
        return queueNew(doc);
    }

    private Document queueNew(Document doc) {
        Document saved = documents.save(doc);
        queue.submit(saved.getId());
        return saved;
    }

    public List<Document> recent(int limit) {
        return documents.findAllByOrderByIdDesc(PageRequest.of(0, Math.max(1, Math.min(limit, 200))));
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
        index.remove(id);
        documents.delete(doc.get());
        storage.delete(doc.get().getStoragePath());
        return true;
    }
}

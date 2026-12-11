package com.plagiarismchecker.service;

import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.repo.DocumentRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;

/**
 * Runs checks in the background. Phase 1: an in-process thread pool. Phase 2: replace with a
 * RabbitMQ producer here and a consumer that calls {@link CheckService#process(long)}.
 */
@Service
public class CheckJobQueue {

    private final Executor executor;
    private final CheckService checkService;
    private final DocumentRepository documents;

    public CheckJobQueue(@Qualifier("checkExecutor") Executor executor, CheckService checkService,
                         DocumentRepository documents) {
        this.executor = executor;
        this.checkService = checkService;
        this.documents = documents;
    }

    public void submit(long documentId) {
        executor.execute(() -> checkService.process(documentId));
    }

    /** Re-queue jobs that were interrupted by a restart. */
    @EventListener(ApplicationReadyEvent.class)
    public void resumeUnfinished() {
        for (Document doc : documents.findByStatusIn(EnumSet.of(DocumentStatus.PENDING, DocumentStatus.PROCESSING))) {
            submit(doc.getId());
        }
    }
}

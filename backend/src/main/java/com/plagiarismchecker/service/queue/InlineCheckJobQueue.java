package com.plagiarismchecker.service.queue;

import com.plagiarismchecker.domain.Document;
import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.repo.DocumentRepository;
import com.plagiarismchecker.service.CheckService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.concurrent.Executor;

/** Checks run on an in-process thread pool (one machine, no RabbitMQ). */
@Service
@ConditionalOnProperty(name = "app.queue.mode", havingValue = "inline", matchIfMissing = true)
public class InlineCheckJobQueue implements CheckJobQueue {

    private final Executor executor;
    private final CheckService checkService;
    private final DocumentRepository documents;

    public InlineCheckJobQueue(@Qualifier("checkExecutor") Executor executor, CheckService checkService,
                               DocumentRepository documents) {
        this.executor = executor;
        this.checkService = checkService;
        this.documents = documents;
    }

    @Override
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

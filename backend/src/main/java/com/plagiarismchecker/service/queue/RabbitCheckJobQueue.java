package com.plagiarismchecker.service.queue;

import com.plagiarismchecker.domain.DocumentStatus;
import com.plagiarismchecker.repo.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** Publishes check jobs to RabbitMQ; {@link CheckJobListener} on a worker runs them. */
@Service
@ConditionalOnProperty(name = "app.queue.mode", havingValue = "rabbit")
public class RabbitCheckJobQueue implements CheckJobQueue {

    private static final Logger log = LoggerFactory.getLogger(RabbitCheckJobQueue.class);

    private final RabbitTemplate rabbit;
    private final DocumentRepository documents;

    public RabbitCheckJobQueue(RabbitTemplate rabbit, DocumentRepository documents) {
        this.rabbit = rabbit;
        this.documents = documents;
    }

    @Override
    public void submit(long documentId) {
        try {
            rabbit.convertAndSend("", RabbitQueueConfig.QUEUE, Long.toString(documentId));
        } catch (AmqpException e) {
            log.warn("Could not queue document {}", documentId, e);
            documents.findById(documentId).ifPresent(doc -> {
                doc.setStatus(DocumentStatus.FAILED);
                doc.setErrorMessage("The job queue is not reachable. Try again in a moment.");
                doc.setCompletedAt(Instant.now());
                documents.save(doc);
            });
        }
    }
}

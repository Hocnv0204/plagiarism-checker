package com.plagiarismchecker.service.queue;

/**
 * Runs checks in the background. {@code app.queue.mode=inline}: a thread pool in this process.
 * {@code app.queue.mode=rabbit}: a message on RabbitMQ, picked up by a worker.
 */
public interface CheckJobQueue {

    void submit(long documentId);
}

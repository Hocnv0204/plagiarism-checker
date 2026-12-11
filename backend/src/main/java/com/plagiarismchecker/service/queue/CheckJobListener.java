package com.plagiarismchecker.service.queue;

import com.plagiarismchecker.service.CheckService;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/**
 * Worker side of the RabbitMQ queue. Runs when {@code app.queue.mode=rabbit} and {@code app.role} is
 * {@code worker} or {@code all}; an {@code api} instance only publishes.
 */
@Component
@ConditionalOnExpression("'${app.queue.mode:inline}' == 'rabbit' and '${app.role:all}' != 'api'")
public class CheckJobListener {

    private final CheckService checkService;

    public CheckJobListener(CheckService checkService) {
        this.checkService = checkService;
    }

    @RabbitListener(queues = RabbitQueueConfig.QUEUE, concurrency = "${app.worker-threads:2}")
    public void onJob(String body) {
        long documentId;
        try {
            documentId = Long.parseLong(body.strip());
        } catch (NumberFormatException e) {
            throw new AmqpRejectAndDontRequeueException("Not a document id: " + body);
        }
        checkService.process(documentId);
    }
}

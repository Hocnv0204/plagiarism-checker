package com.plagiarismchecker.service.queue;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Queues for {@code app.queue.mode=rabbit}. A job that still fails after the listener's retries
 * (spring.rabbitmq.listener.simple.retry) is moved to {@value #DEAD_LETTER_QUEUE} for inspection.
 */
@Configuration
@ConditionalOnProperty(name = "app.queue.mode", havingValue = "rabbit")
public class RabbitQueueConfig {

    public static final String QUEUE = "check.jobs";
    public static final String DEAD_LETTER_QUEUE = "check.jobs.dlq";

    @Bean
    public Queue checkJobsQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    public Queue checkJobsDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }
}

package com.plagiarismchecker.config;

import com.plagiarismchecker.core.DetectionSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Phase 1 runs checks on an in-process thread pool instead of RabbitMQ (see the design's
 * "Chạy trên máy local" section). Swap {@link com.plagiarismchecker.service.CheckJobQueue} for a
 * RabbitMQ-backed implementation in phase 2.
 */
@Configuration
@EnableAsync
public class AppConfig {

    @Bean
    public DetectionSettings detectionSettings(AppProperties properties) {
        return properties.detection().toSettings();
    }

    @Bean(name = "checkExecutor")
    public Executor checkExecutor(AppProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.workerThreads());
        executor.setMaxPoolSize(properties.workerThreads());
        executor.setQueueCapacity(10_000);
        executor.setThreadNamePrefix("check-");
        executor.initialize();
        return executor;
    }
}

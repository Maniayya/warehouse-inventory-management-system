package com.maniayya.wms.upload;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** The thread pool that processes uploads, and clean-up after a restart. */
@Configuration
@EnableAsync
public class UploadConfig {

    static final String EXECUTOR = "uploadExecutor";

    /**
     * Two files at a time and twenty waiting. A bounded queue means a flood of uploads is
     * refused (503) instead of filling the memory.
     */
    @Bean(EXECUTOR)
    ThreadPoolTaskExecutor uploadExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(20);
        executor.setThreadNamePrefix("upload-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }

    @Bean
    ApplicationRunner failInterruptedUploads(UploadJobTracker tracker) {
        return args -> tracker.failUnfinished();
    }
}

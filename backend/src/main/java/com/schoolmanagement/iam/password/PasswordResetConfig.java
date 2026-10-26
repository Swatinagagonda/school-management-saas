package com.schoolmanagement.iam.password;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableConfigurationProperties(PasswordResetProperties.class)
public class PasswordResetConfig {

    /**
     * Where reset emails are sent from: off the request thread, so the
     * response time for a known address is the same as for an unknown one,
     * and a slow mail server never holds up the page. Virtual threads, and a
     * small cap so a burst of requests cannot open unbounded SMTP connections.
     */
    @Bean("passwordResetMailExecutor")
    TaskExecutor passwordResetMailExecutor() {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("password-reset-mail-");
        executor.setVirtualThreads(true);
        executor.setConcurrencyLimit(4);
        return executor;
    }

    /**
     * Where a reset request is worked on: looking the address up and storing
     * the link, off the request thread, so every request answers in the same
     * time (before-launch list, item 5). Two threads and a queue of 200; a
     * request that finds the queue full is dropped, never waited on, because
     * a wait would show again in the answer time.
     */
    @Bean("passwordResetWorkExecutor")
    TaskExecutor passwordResetWorkExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("password-reset-work-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(200);
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.AbortPolicy());
        executor.initialize();
        return executor;
    }
}

package com.schoolmanagement.iam.password;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;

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
}

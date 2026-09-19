package com.schoolmanagement.config;

import org.apache.commons.logging.Log;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.boot.logging.DeferredLogFactory;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

import java.util.ArrayList;
import java.util.List;

/**
 * Reports, at startup, which configuration sources were loaded and whether the
 * required settings resolved.
 *
 * <p><strong>Why this exists.</strong> {@code spring.config.import} resolves
 * paths against the process working directory, and {@code optional:} skips a
 * missing file silently. A .env that is not found therefore does not fail
 * where the problem is -- it fails much later, as
 * {@code 'url' must start with "jdbc"} from the datasource, which points at
 * entirely the wrong thing. One line of log at startup removes that whole
 * class of confusion.
 *
 * <p><strong>This class never logs a configuration value.</strong> It reports
 * only whether a key resolved. Secrets must not reach log files, which are
 * routinely copied into tickets and chat messages.
 */
public class ConfigDiagnostics implements EnvironmentPostProcessor, Ordered {

    /** Settings the application cannot run without. */
    private static final List<String> REQUIRED_KEYS = List.of("DB_URL", "DB_USERNAME", "DB_PASSWORD");

    private final Log log;

    /**
     * Spring Boot injects a {@link DeferredLogFactory} into this constructor.
     *
     * <p>An EnvironmentPostProcessor runs before the logging system is
     * initialised, so an ordinary logger here writes into the void. A deferred
     * log buffers the messages and Boot replays them once logging is ready.
     */
    public ConfigDiagnostics(DeferredLogFactory logFactory) {
        this.log = logFactory.getLog(ConfigDiagnostics.class);
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<String> envFilesLoaded = new ArrayList<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            String name = source.getName();
            if (name != null && name.contains(".env")) {
                envFilesLoaded.add(name);
            }
        }

        String workingDirectory = System.getProperty("user.dir");

        if (envFilesLoaded.isEmpty()) {
            log.warn("No .env file was loaded. Working directory: " + workingDirectory);
        } else {
            log.info("Loaded .env from: " + envFilesLoaded);
        }

        List<String> missing = REQUIRED_KEYS.stream()
                .filter(key -> {
                    String value = environment.getProperty(key);
                    return value == null || value.isBlank();
                })
                .toList();

        if (missing.isEmpty()) {
            // Presence only. Never the value, and never a hash of it.
            log.info("Required configuration present: " + REQUIRED_KEYS);
            return;
        }

        // Deliberately not thrown. Web-slice tests do not need a datasource, and
        // failing here would break them for no benefit. A loud, actionable log
        // immediately above the real failure is enough to diagnose it.
        log.error("""

                =====================================================================
                 MISSING CONFIGURATION: %s

                 Working directory : %s
                 .env loaded from  : %s

                 Fix: copy .env.example to .env in the repository root and set the
                 missing values. .env is git-ignored; never put real credentials in
                 .env.example, which IS committed.
                =====================================================================""".formatted(
                missing,
                workingDirectory,
                envFilesLoaded.isEmpty() ? "none" : envFilesLoaded));
    }

    @Override
    public int getOrder() {
        // Must run after ConfigDataEnvironmentPostProcessor, otherwise the
        // imported .env property sources are not present yet and this would
        // always report "no .env loaded".
        return Ordered.LOWEST_PRECEDENCE;
    }
}

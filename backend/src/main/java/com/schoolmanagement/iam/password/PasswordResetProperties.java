package com.schoolmanagement.iam.password;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Typed binding for {@code app.password-reset.*}.
 *
 * @param tokenTtl        how long an emailed link works. Short: the link is a
 *                        password, sitting in an inbox.
 * @param frontendBaseUrl where the reset page lives; the link is
 *                        {@code <base>/reset-password#token=...}
 * @param mailFrom        the From address. Blank means email is not
 *                        configured, whatever {@code spring.mail.*} says.
 * @param logLinks        write the link to the log when no email can be sent.
 *                        For local development ONLY: a logged link is a
 *                        working password reset for whoever reads the log.
 * @param cooldown        minimum time between two links for one account
 * @param maxPerHour      most links one account can be sent in an hour
 */
@ConfigurationProperties(prefix = "app.password-reset")
public record PasswordResetProperties(
        Duration tokenTtl,
        String frontendBaseUrl,
        String mailFrom,
        boolean logLinks,
        Duration cooldown,
        Integer maxPerHour
) {

    public PasswordResetProperties {
        tokenTtl = tokenTtl == null ? Duration.ofMinutes(30) : tokenTtl;
        frontendBaseUrl = frontendBaseUrl == null || frontendBaseUrl.isBlank()
                ? "http://localhost:5173"
                : frontendBaseUrl.replaceAll("/+$", "");
        cooldown = cooldown == null ? Duration.ofMinutes(1) : cooldown;
        maxPerHour = maxPerHour == null ? 5 : maxPerHour;
    }

    public boolean emailConfigured() {
        return mailFrom != null && !mailFrom.isBlank();
    }
}

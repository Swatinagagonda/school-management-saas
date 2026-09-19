package com.schoolmanagement.security.jwt;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * JWT settings, bound from {@code app.jwt.*}.
 *
 * <p>{@code @Validated} makes a missing or too-short secret a <em>startup</em>
 * failure rather than a runtime one. An application that boots with a weak
 * signing key and only fails when someone forges a token is far worse than one
 * that refuses to start.
 *
 * @param secret          Base64-encoded signing key, at least 256 bits.
 *                        Supplied only by the environment; there is no default.
 * @param accessTokenTtl  lifetime of an access token. Short by design: a JWT
 *                        cannot be revoked, so its blast radius is its lifetime.
 * @param refreshTokenTtl lifetime of a refresh token, which IS revocable.
 * @param issuer          the {@code iss} claim.
 * @param maxFailedLoginAttempts attempts before an account is locked.
 * @param lockoutDuration how long a lockout lasts.
 */
@Validated
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(

        @NotBlank(message = "JWT_SECRET must be set")
        String secret,

        @NotNull Duration accessTokenTtl,
        @NotNull Duration refreshTokenTtl,
        @NotBlank String issuer,
        int maxFailedLoginAttempts,
        @NotNull Duration lockoutDuration
) {

    /** Minimum key length for HMAC-SHA256, as required by RFC 7518. */
    private static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        issuer = issuer == null || issuer.isBlank() ? "school-management" : issuer;
        maxFailedLoginAttempts = maxFailedLoginAttempts <= 0 ? 5 : maxFailedLoginAttempts;
        accessTokenTtl = accessTokenTtl == null ? Duration.ofMinutes(15) : accessTokenTtl;
        refreshTokenTtl = refreshTokenTtl == null ? Duration.ofDays(7) : refreshTokenTtl;
        lockoutDuration = lockoutDuration == null ? Duration.ofMinutes(15) : lockoutDuration;
    }

    /**
     * Fails fast if the configured secret is too weak to sign with.
     *
     * <p>Called at startup. The message never includes the secret itself.
     */
    public void validateSecretStrength(byte[] decodedKey) {
        if (decodedKey.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET is too short: %d bytes decoded, at least %d required. "
                            .formatted(decodedKey.length, MIN_SECRET_BYTES)
                            + "Generate one with: openssl rand -base64 64");
        }
    }
}

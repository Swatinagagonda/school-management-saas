package com.schoolmanagement.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Typed binding for {@code app.cors.*}.
 *
 * <p>Typed properties beat scattered {@code @Value} annotations: the values are
 * validated and bound once, in one place, and a typo becomes a startup failure
 * instead of a null at runtime.
 *
 * @param allowedOrigins exact frontend origins permitted to call this API.
 *                       Never a wildcard in production -- a wildcard combined
 *                       with credentials would let any site call the API with
 *                       the user's session.
 */
@ConfigurationProperties(prefix = "app.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }
}

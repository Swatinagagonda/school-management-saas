package com.schoolmanagement.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web-layer configuration.
 *
 * <p>CORS used to be registered here. It now lives in {@code SecurityConfig},
 * because Spring Security installs its own CORS filter ahead of Spring MVC:
 * configuring it in both places means the MVC mapping is never consulted, and
 * two sources of truth for an access-control rule is exactly the sort of thing
 * that drifts into a vulnerability.
 *
 * <p>Kept as the home for future MVC concerns such as argument resolvers,
 * interceptors and formatters.
 */
@Configuration
@EnableConfigurationProperties(CorsProperties.class)
public class WebConfig implements WebMvcConfigurer {
}

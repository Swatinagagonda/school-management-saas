package com.schoolmanagement.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger UI metadata.
 *
 * <p>Guarded by the same property that enables the docs endpoint, so this bean
 * is not even created in production. Publishing a complete, browsable map of
 * every endpoint and payload is a gift to an attacker.
 */
@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
public class OpenApiConfig {

    @Bean
    public OpenAPI schoolManagementOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("School Management SaaS API")
                        .version("v1")
                        .description("""
                                Multi-tenant school management platform.

                                Tenant scope is derived from the authenticated principal, \
                                never from a request parameter. Authentication is added in \
                                Phase 3.""")
                        .contact(new Contact().name("School Management SaaS"))
                        .license(new License().name("Proprietary")));
    }
}

package com.schoolmanagement.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Production reads the client's address from X-Forwarded-For only when it
 * comes from a proxy named in TRUSTED_PROXIES; with none named, nobody's
 * header is believed (Phase 16 review, finding 2).
 */
@DisplayName("Production proxy settings")
class ProductionProxySettingsTest {

    @Test
    @DisplayName("forwarded addresses are believed only from the proxies in TRUSTED_PROXIES, none by default")
    void trustedProxiesOnly() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("prod", new ClassPathResource("application-prod.yml"));
        PropertySource<?> prod = sources.get(0);

        assertThat(prod.getProperty("server.forward-headers-strategy")).hasToString("native");
        assertThat(prod.getProperty("server.tomcat.remoteip.internal-proxies")).hasToString("${TRUSTED_PROXIES:}");
        assertThat(prod.getProperty("server.tomcat.remoteip.remote-ip-header")).hasToString("x-forwarded-for");
    }
}

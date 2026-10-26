package com.schoolmanagement.security.proxy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Production's forwarded-address settings (application-prod.yml) with
 * TRUSTED_PROXIES left empty: no proxy is trusted, so X-Forwarded-For is
 * ignored and nobody can choose the address the server sees. Every wrong
 * sign-in below counts against the one real connection.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.internal-proxies=",
        "server.tomcat.remoteip.remote-ip-header=x-forwarded-for",
        "server.tomcat.remoteip.protocol-header=x-forwarded-proto",
        "app.security.rate-limits.sign-in-failures-per-minute=3"})
@ActiveProfiles("test")
@DisplayName("TRUSTED_PROXIES not set")
class TrustedProxiesUnsetTest {

    @LocalServerPort
    private int port;

    @Test
    @DisplayName("a forged X-Forwarded-For is ignored: the fourth wrong sign-in is refused whatever it claims")
    void forgedHeaderIsIgnored() throws Exception {
        assertThat(ForwardedAddressCheck.wrongSignIns(port, 5)).containsExactly(401, 401, 401, 429, 429);
    }
}

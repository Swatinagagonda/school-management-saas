package com.schoolmanagement.security.proxy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Production's forwarded-address settings with TRUSTED_PROXIES naming the
 * proxy. Here the "proxy" is this machine (the test connects from
 * 127.0.0.1), written the way the documentation says to write an address:
 * anchored, dots escaped. Its X-Forwarded-For is now believed, so each
 * claimed client address is counted on its own and none reaches the limit.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1|0:0:0:0:0:0:0:1",
        "server.tomcat.remoteip.remote-ip-header=x-forwarded-for",
        "server.tomcat.remoteip.protocol-header=x-forwarded-proto",
        "app.security.rate-limits.sign-in-failures-per-minute=3"})
@ActiveProfiles("test")
@DisplayName("TRUSTED_PROXIES set to the proxy's address")
class TrustedProxiesSetTest {

    @LocalServerPort
    private int port;

    @Test
    @DisplayName("the trusted proxy's X-Forwarded-For is used: five different clients, five ordinary refusals")
    void trustedHeaderIsUsed() throws Exception {
        assertThat(ForwardedAddressCheck.wrongSignIns(port, 5)).containsExactly(401, 401, 401, 401, 401);
    }
}

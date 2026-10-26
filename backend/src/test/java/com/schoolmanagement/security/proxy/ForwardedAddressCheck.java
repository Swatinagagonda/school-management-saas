package com.schoolmanagement.security.proxy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shared by the two TRUSTED_PROXIES tests: wrong sign-ins sent to a real
 * Tomcat (not MockMvc, which skips the server's forwarded-address handling),
 * each claiming a different X-Forwarded-For. The sign-in limit counts
 * failures per address, so its answers show which address the server
 * believed: the connection's own, or the one in the header.
 */
final class ForwardedAddressCheck {

    private ForwardedAddressCheck() {
    }

    /** The status of each wrong sign-in, each sent with a different forwarded address. */
    static List<Integer> wrongSignIns(int port, int count) throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                    .header("Content-Type", "application/json")
                    .header("X-Forwarded-For", "203.0.113." + (10 + i))
                    .POST(HttpRequest.BodyPublishers.ofString(
                            "{\"email\":\"nobody-" + UUID.randomUUID() + "@example.com\",\"password\":\"Wrong-Pass-2026\"}"))
                    .build();
            statuses.add(http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());
        }
        return statuses;
    }
}

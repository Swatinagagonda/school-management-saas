package com.schoolmanagement.system;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Basic service metadata.
 *
 * <p>Deliberately says nothing about the environment, versions of dependencies,
 * or the database -- those are useful to an attacker and useless to a client.
 * Detailed health lives behind Actuator.
 */
@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System", description = "Service metadata")
public class SystemController {

    private final String applicationName;
    private final String version;

    public SystemController(
            @Value("${spring.application.name}") String applicationName,
            @Value("${app.version:0.0.1-SNAPSHOT}") String version) {
        this.applicationName = applicationName;
        this.version = version;
    }

    @GetMapping("/info")
    @Operation(summary = "Service name, version and current server time")
    public SystemInfoResponse info() {
        return new SystemInfoResponse(applicationName, version, "UP", Instant.now());
    }
}

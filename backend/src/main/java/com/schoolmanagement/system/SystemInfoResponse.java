package com.schoolmanagement.system;

import java.time.Instant;

/**
 * Response for GET /api/v1/system/info.
 *
 * @param application service name
 * @param version     build version
 * @param status      simple liveness indicator
 * @param serverTime  current server time, UTC
 */
public record SystemInfoResponse(
        String application,
        String version,
        String status,
        Instant serverTime
) {
}

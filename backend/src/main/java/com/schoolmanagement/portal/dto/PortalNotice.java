package com.schoolmanagement.portal.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * A notice on the portal board.
 *
 * <p>No audience, status or targeting fields: those are how staff manage a
 * notice, not what a family reads.
 */
public record PortalNotice(
        UUID id,
        String title,
        String content,
        boolean pinned,
        Instant publishFrom,
        Instant publishedAt
) {
}

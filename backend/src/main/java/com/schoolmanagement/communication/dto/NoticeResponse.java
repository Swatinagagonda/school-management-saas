package com.schoolmanagement.communication.dto;

import com.schoolmanagement.communication.NoticeAudience;
import com.schoolmanagement.communication.NoticeStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * A notice as the API returns it.
 *
 * @param audienceLabel   the audience in words, so the UI does not re-implement it
 * @param reachesAccounts true for every audience since the portal: each one
 *                        resolves to accounts. Kept in the contract so clients
 *                        built against it keep working; whether a particular
 *                        publication reached anyone is the publish response's
 *                        recipient count and reason
 *                        yet -- the UI uses it to warn before publishing rather
 *                        than after
 * @param current         whether it is live right now (NOT-2)
 */
public record NoticeResponse(
        UUID id,
        String title,
        String content,
        NoticeAudience audience,
        String audienceLabel,
        boolean reachesAccounts,
        UUID targetClassId,
        String targetClassName,
        UUID targetSectionId,
        String targetSectionName,
        Instant publishFrom,
        Instant publishUntil,
        NoticeStatus status,
        boolean pinned,
        boolean current,
        Instant publishedAt,
        Instant createdAt
) {
}

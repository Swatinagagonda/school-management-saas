package com.schoolmanagement.communication.dto;

import com.schoolmanagement.communication.NotificationType;

import java.time.Instant;
import java.util.UUID;

/** One item in the inbox (NOT-3). */
public record NotificationResponse(
        UUID id,
        NotificationType type,
        String title,
        String body,
        String link,
        String entityType,
        boolean read,
        Instant readAt,
        Instant createdAt
) {
}

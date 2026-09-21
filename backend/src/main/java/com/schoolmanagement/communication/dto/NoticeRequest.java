package com.schoolmanagement.communication.dto;

import com.schoolmanagement.communication.NoticeAudience;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * A notice to compose or edit (NOT-1, NOT-2).
 *
 * <p>Carries no status. A notice is created as a draft and becomes published
 * only through {@code POST /notices/{id}/publish}, because publication fans
 * out to real inboxes and is not the sort of thing that should be reachable by
 * setting a field on an update.
 *
 * @param targetClassId   required when the audience is CLASS, forbidden otherwise
 * @param targetSectionId required when the audience is SECTION, forbidden otherwise
 * @param publishFrom     when it should go live; defaults to publication time
 * @param publishUntil    when it stops being current; null means "until archived"
 */
public record NoticeRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 200, message = "Title cannot exceed 200 characters") String title,

        @NotBlank(message = "Content is required") String content,

        @NotNull(message = "Audience is required") NoticeAudience audience,

        UUID targetClassId,

        UUID targetSectionId,

        Instant publishFrom,

        Instant publishUntil,

        boolean pinned
) {
}

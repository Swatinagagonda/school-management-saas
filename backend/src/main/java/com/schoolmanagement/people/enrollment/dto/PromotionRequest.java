package com.schoolmanagement.people.enrollment.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Moving a section's students up to next year's class.
 *
 * @param fromSectionId the section they are in now (current session)
 * @param toSessionId   next year's session; must start after the current one
 * @param toSectionId   where they go, usually the next class up
 * @param studentIds    who is promoted; anyone left out stays where they are
 *                      (a student being held back is simply not ticked)
 */
public record PromotionRequest(
        @NotNull(message = "The section to promote from is required") UUID fromSectionId,
        @NotNull(message = "The session to promote into is required") UUID toSessionId,
        @NotNull(message = "The section to promote into is required") UUID toSectionId,
        @NotEmpty(message = "Choose at least one student to promote")
        @Size(max = 200, message = "A section cannot hold more than 200 students")
        List<UUID> studentIds
) {
}

package com.schoolmanagement.people.enrollment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Promoting a section with one choice per student (owner, 2026-11-06): move up, keep in the same class
 * (detained), or mark as passed out from the top class. Students not listed are not placed yet.
 */
public record PromotionPlanRequest(
        @NotNull(message = "The section to promote from is required") UUID fromSectionId,
        @NotNull(message = "The session to promote into is required") UUID toSessionId,
        @NotEmpty(message = "Choose what happens to at least one student")
        @Size(max = 200, message = "A section cannot hold more than 200 students")
        List<@Valid Choice> choices
) {

    public enum Action {
        /** Placed in a section of a higher class next year. */
        MOVE_UP,
        /** Kept in a section of the same class next year (detained). */
        KEEP,
        /** Finished the top class: marked Passed out, not placed. */
        PASS_OUT
    }

    /** One student's choice. A section and roll number for MOVE_UP and KEEP; none for PASS_OUT. */
    public record Choice(
            @NotNull UUID studentId,
            @NotNull Action action,
            UUID toSectionId,
            @Size(max = 20) String rollNumber
    ) {
    }
}

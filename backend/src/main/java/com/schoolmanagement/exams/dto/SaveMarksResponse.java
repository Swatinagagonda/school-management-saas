package com.schoolmanagement.exams.dto;

import java.util.UUID;

/**
 * The outcome of saving a grid.
 *
 * <p>{@code created} and {@code updated} are reported separately because that
 * is how idempotent entry is observable: saving the same grid twice must show
 * all-created then all-updated, never created twice.
 */
public record SaveMarksResponse(
        UUID scheduleId,
        int created,
        int updated,
        int absent,
        int passed,
        int failed,
        String highest,
        String average
) {
}

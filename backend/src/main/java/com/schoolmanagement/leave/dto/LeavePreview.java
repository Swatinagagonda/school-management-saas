package com.schoolmanagement.leave.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * What a request for these dates would be: its working days, the days
 * skipped and why, and what would stop it being sent (null when nothing).
 *
 * <p>{@code recordedDirectly}: nobody else could approve it, so sending it
 * records it straight away.
 */
public record LeavePreview(String days, List<SkippedDay> skipped, String problem, boolean recordedDirectly) {

    public record SkippedDay(LocalDate date, String why) {
    }
}

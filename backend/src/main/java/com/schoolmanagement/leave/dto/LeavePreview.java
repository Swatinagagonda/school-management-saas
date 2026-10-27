package com.schoolmanagement.leave.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * What a request for these dates would be: its working days, the days
 * skipped and why, and what would stop it being sent (null when nothing).
 */
public record LeavePreview(String days, List<SkippedDay> skipped, String problem) {

    public record SkippedDay(LocalDate date, String why) {
    }
}

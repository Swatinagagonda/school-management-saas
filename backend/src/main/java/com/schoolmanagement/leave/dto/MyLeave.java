package com.schoolmanagement.leave.dto;

import com.schoolmanagement.leave.LeaveType;

import java.time.LocalDate;
import java.util.List;

/**
 * Your own leave: every request, newest first, and the approved days taken
 * this year by type. "This year" is the current academic session, or the
 * calendar year when the school has none.
 */
public record MyLeave(
        List<LeaveDetail> requests,
        List<Taken> taken,
        String yearLabel,
        LocalDate yearFrom,
        LocalDate yearTo) {

    public record Taken(LeaveType leaveType, String days) {
    }
}

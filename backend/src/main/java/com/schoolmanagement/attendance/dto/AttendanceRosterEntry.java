package com.schoolmanagement.attendance.dto;

import com.schoolmanagement.attendance.AttendanceStatus;

import java.util.UUID;

/**
 * One row of the marking screen.
 *
 * <p>{@code status} is null when the student has not been marked yet, which is
 * how the UI distinguishes "not yet taken" from "marked present". Defaulting
 * it to PRESENT here would let a teacher submit a blank register and record a
 * full house they never checked.
 */
public record AttendanceRosterEntry(
        UUID studentId,
        String admissionNumber,
        String studentName,
        String rollNumber,
        AttendanceStatus status,
        String remarks
) {
}

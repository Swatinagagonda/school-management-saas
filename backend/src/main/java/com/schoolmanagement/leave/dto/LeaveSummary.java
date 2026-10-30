package com.schoolmanagement.leave.dto;

import com.schoolmanagement.leave.LeaveKind;
import com.schoolmanagement.leave.LeaveStatus;
import com.schoolmanagement.leave.LeaveType;
import com.schoolmanagement.people.staff.StaffType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A request as a row: on the dashboard card and in the list.
 *
 * <p>Deliberately without the reason. A reason is often about someone's
 * health, and a row is seen by whoever is near the screen; the reason is in
 * {@link LeaveDetail}, opened by the person deciding.
 *
 * <p>For a student, {@code name} is the child's, {@code designation} their
 * class ("Class 5 A") and the staff fields are empty.
 *
 * @param clash    the busiest of its days for others like them, or null
 * @param yours    the signed-in person asked for it, so they cannot decide on it
 * @param rerouted a student's request sent past the class teacher, who is away or missing
 * @param selfRecorded recorded by the person themselves, as nobody else could approve it
 */
public record LeaveSummary(
        UUID id,
        LeaveKind kind,
        LeaveStatus status,
        UUID staffId,
        UUID studentId,
        String name,
        String designation,
        StaffType staffType,
        String photoUrl,
        LeaveType leaveType,
        LocalDate fromDate,
        LocalDate toDate,
        boolean halfDay,
        String days,
        LocalDate cutShortOn,
        Instant requestedAt,
        Clash clash,
        boolean yours,
        boolean rerouted,
        boolean selfRecorded) {

    /**
     * On {@code date}, {@code others} others are already on approved leave:
     * other teachers (or other staff), or for a student others in {@code group}, their class.
     */
    public record Clash(LocalDate date, int others, boolean teaching, String group) {
    }
}

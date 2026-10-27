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
 * @param clash   the busiest of its days for others like them, or null
 * @param yours   the signed-in person asked for it, so they cannot decide on it
 */
public record LeaveSummary(
        UUID id,
        LeaveKind kind,
        LeaveStatus status,
        UUID staffId,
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
        boolean yours) {

    /** On {@code date}, {@code others} other teachers (or other staff) are already on approved leave. */
    public record Clash(LocalDate date, int others, boolean teaching) {
    }
}

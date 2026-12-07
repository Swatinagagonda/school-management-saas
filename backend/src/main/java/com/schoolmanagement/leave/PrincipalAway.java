package com.schoolmanagement.leave;

import com.schoolmanagement.attendance.staff.AttendanceSource;
import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.attendance.staff.StaffAttendanceRepository;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.communication.AudienceRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * "Principal away" (owner, 2026-12-07): one button, pressed by the principal or an admin, with an end date. While
 * every active principal is away, the school's leave goes to the admins; when they are back, to the principal again.
 *
 * <p>Kept in the principal's staff attendance, no new table: each working day until the end date is marked "Leave"
 * with the remark {@link #REMARK}, so the register and salary show it too. A day they were already at school keeps
 * its status and only carries the remark. A principal with no staff record cannot be marked away.
 */
@Component
public class PrincipalAway {

    public static final String REMARK = "Principal away";
    static final String MARKED = "PRINCIPAL_AWAY";
    static final String ENDED = "PRINCIPAL_BACK";

    /** What everyone sees: whether the principal is away, until when, and whether this reader may change it. */
    public record Status(boolean away, LocalDate until, boolean canChange, boolean principalHasStaffRecord) {
    }

    private final AudienceRepository audiences;
    private final StaffRepository staff;
    private final StaffAttendanceRepository attendance;
    private final LeaveDays leaveDays;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final AuditLogService audit;

    public PrincipalAway(AudienceRepository audiences, StaffRepository staff, StaffAttendanceRepository attendance,
                         LeaveDays leaveDays, CurrentUser currentUser, SchoolClock clock, AuditLogService audit) {
        this.audiences = audiences;
        this.staff = staff;
        this.attendance = attendance;
        this.leaveDays = leaveDays;
        this.currentUser = currentUser;
        this.clock = clock;
        this.audit = audit;
    }

    /** The school's active principals. */
    public List<Long> principals(Long schoolId) {
        return audiences.findActiveUserIdsWithRole(schoolId, "PRINCIPAL");
    }

    /** Whether this principal is marked away on {@code day}: inside a stretch of their "Principal away" days. */
    public boolean isAway(Long principalUserId, LocalDate day) {
        Optional<Staff> record = staff.findByUserId(principalUserId);
        if (record.isEmpty()) {
            return false;
        }
        List<StaffAttendance> days = awayDays(record.get(), day.minusDays(60), day.plusDays(400));
        return days.stream().anyMatch(d -> !d.getAttendanceDate().isAfter(day))
                && days.stream().anyMatch(d -> !d.getAttendanceDate().isBefore(day));
    }

    /** The active principals here today (not marked away): they decide; none, and the admins do. */
    public List<Long> principalsHere(Long schoolId) {
        LocalDate today = clock.today();
        return principals(schoolId).stream().filter(p -> !isAway(p, today)).toList();
    }

    /** Whether the school has principals and every one of them is away today: then the admins decide. */
    public boolean allAway(Long schoolId) {
        List<Long> principals = principals(schoolId);
        LocalDate today = clock.today();
        return !principals.isEmpty() && principals.stream().allMatch(p -> isAway(p, today));
    }

    @Transactional(readOnly = true)
    public Status status() {
        Long schoolId = TenantContext.require();
        List<Long> principals = principals(schoolId);
        LocalDate today = clock.today();
        boolean away = !principals.isEmpty() && principals.stream().allMatch(p -> isAway(p, today));
        LocalDate until = null;
        if (away) {
            for (Long p : principals) {
                LocalDate last = staff.findByUserId(p)
                        .map(s -> awayDays(s, today, today.plusDays(400)))
                        .flatMap(days -> days.isEmpty() ? Optional.<LocalDate>empty()
                                : Optional.of(days.getLast().getAttendanceDate()))
                        .orElse(null);
                if (last != null && (until == null || last.isBefore(until))) {
                    until = last;
                }
            }
        }
        boolean records = !principals.isEmpty() && principals.stream().allMatch(p -> staff.findByUserId(p).isPresent());
        return new Status(away, until, mayChange(), records);
    }

    /**
     * Marks the principal away from today until {@code until}: the principal marks themself; an admin marks every
     * active principal. Each working day becomes "Leave" (a day already at school keeps its status).
     */
    @Transactional
    public Status markAway(LocalDate until) {
        requireMayChange();
        LocalDate today = clock.today();
        if (until == null || until.isBefore(today)) {
            throw new BusinessRuleException("Choose today or a later date.");
        }
        if (until.isAfter(today.plusDays(90))) {
            throw new BusinessRuleException("At most 90 days at a time.");
        }
        for (Staff principal : whom()) {
            for (LocalDate day : leaveDays.forStaff(principal, today, until, false).working()) {
                StaffAttendance row = attendance.findByStaffIdAndAttendanceDate(principal.getId(), day).orElse(null);
                if (row == null) {
                    row = new StaffAttendance(principal, day, StaffAttendanceStatus.LEAVE, AttendanceSource.LEAVE, currentUser.id());
                    row.markLeave(REMARK, currentUser.id());
                } else if (row.getStatus().isAtSchool()) {
                    row.mark(row.getStatus(), REMARK, currentUser.id());
                } else {
                    row.markLeave(REMARK, currentUser.id());
                }
                attendance.save(row);
            }
            audit.record(MARKED, "STAFF", principal.getUuid().toString(), null,
                    Map.of("from", today.toString(), "until", until.toString()));
        }
        return status();
    }

    /** "Back": today and later are no longer away; the principal decides again. */
    @Transactional
    public Status back() {
        requireMayChange();
        LocalDate today = clock.today();
        for (Staff principal : whom()) {
            for (StaffAttendance row : awayDays(principal, today, today.plusDays(400))) {
                if (row.getStatus() == StaffAttendanceStatus.LEAVE && row.getSource() == AttendanceSource.LEAVE) {
                    attendance.delete(row);
                } else {
                    row.mark(row.getStatus(), null, currentUser.id());
                    attendance.save(row);
                }
            }
            audit.record(ENDED, "STAFF", principal.getUuid().toString(), null, Map.of("from", today.toString()));
        }
        return status();
    }

    private List<StaffAttendance> awayDays(Staff principal, LocalDate from, LocalDate to) {
        return attendance.findByStaffIdAndRemarksAndAttendanceDateBetweenOrderByAttendanceDate(principal.getId(), REMARK, from, to);
    }

    /** The principal themself, or (for an admin) every active principal with a staff record. */
    private List<Staff> whom() {
        boolean principal = hasRole("PRINCIPAL");
        List<Staff> people = new ArrayList<>();
        if (principal) {
            staff.findByUserId(currentUser.id()).ifPresent(people::add);
        } else {
            principals(TenantContext.require()).forEach(p -> staff.findByUserId(p).ifPresent(people::add));
        }
        if (people.isEmpty()) {
            throw new BusinessRuleException("Add the principal under Teachers & staff first.");
        }
        return people;
    }

    private boolean mayChange() {
        return hasRole("PRINCIPAL") || (hasRole("SCHOOL_ADMIN") && currentUser.has("leave:approve"));
    }

    private void requireMayChange() {
        if (!mayChange()) {
            throw new BusinessRuleException("Only the principal or an admin who approves leave can change this.");
        }
    }

    private boolean hasRole(String role) {
        return currentUser.principal().map(p -> p.rolesAsList().contains(role)).orElse(false);
    }
}

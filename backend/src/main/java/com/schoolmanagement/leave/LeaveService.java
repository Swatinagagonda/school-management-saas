package com.schoolmanagement.leave;

import com.schoolmanagement.attendance.staff.AttendanceSource;
import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.attendance.staff.StaffAttendanceRepository;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.common.storage.ImageUpload;
import com.schoolmanagement.communication.AudienceResolver;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.leave.dto.AskLeaveRequest;
import com.schoolmanagement.leave.dto.LeaveDetail;
import com.schoolmanagement.leave.dto.LeavePreview;
import com.schoolmanagement.leave.dto.LeavePreviewRequest;
import com.schoolmanagement.leave.dto.LeaveSummary;
import com.schoolmanagement.leave.dto.MyLeave;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Staff leave: asked for by the person themselves, decided by someone with
 * leave:approve (the principal, or a school admin), never by the person who
 * asked.
 *
 * <p>Approving marks each working day "Leave" in staff attendance, so the
 * register and salary (which pays leave) follow without anyone re-entering
 * it. A day they turn out to be at school stays as it is: a card scanned on a
 * leave day wins. Calling off approved leave takes back the days not yet
 * reached.
 */
@Service
public class LeaveService {

    private static final Logger log = LoggerFactory.getLogger(LeaveService.class);

    /** How far back sick leave may be asked for. */
    static final int SICK_DAYS_BACK = 7;

    /** The longest single request, in calendar days. */
    static final int MAX_SPAN_DAYS = 60;

    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM");
    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy");

    private final LeaveRequestRepository requests;
    private final StaffRepository staffRepository;
    private final StaffAttendanceRepository attendance;
    private final LeaveDays leaveDays;
    private final AcademicSessionRepository sessions;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final ApplicationEventPublisher events;
    private final AudienceResolver audiences;
    /** Who decides (owner, 2026-12-07): the principal; an admin only where there is none. */
    private final LeaveDecider decider;

    public LeaveService(LeaveRequestRepository requests,
                        StaffRepository staffRepository,
                        StaffAttendanceRepository attendance,
                        LeaveDays leaveDays,
                        AcademicSessionRepository sessions,
                        UserRepository users,
                        CurrentUser currentUser,
                        SchoolClock clock,
                        ApplicationEventPublisher events,
                        AudienceResolver audiences,
                        LeaveDecider decider) {
        this.requests = requests;
        this.staffRepository = staffRepository;
        this.attendance = attendance;
        this.leaveDays = leaveDays;
        this.sessions = sessions;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
        this.audiences = audiences;
        this.decider = decider;
    }

    // =====================================================================
    // Asking: your own leave
    // =====================================================================

    /** The working days these dates would be, and anything that would stop the request. Nothing is saved. */
    @Transactional(readOnly = true)
    public LeavePreview preview(LeavePreviewRequest request) {
        Staff me = myStaff();
        LeaveDays.Count count = leaveDays.forStaff(me, request.fromDate(),
                request.toDate().isBefore(request.fromDate()) ? request.fromDate() : request.toDate(),
                request.halfDay());
        String problem;
        try {
            check(me, request.leaveType(), request.fromDate(), request.toDate(), request.halfDay(), count);
            problem = null;
        } catch (BusinessRuleException refused) {
            problem = refused.getMessage();
        }
        return new LeavePreview(days(count.days()),
                count.skipped().stream().map(s -> new LeavePreview.SkippedDay(s.date(), s.why())).toList(),
                problem, nobodyElseDecides());
    }

    @Transactional
    public LeaveDetail ask(AskLeaveRequest request) {
        Staff me = myStaff();
        LeaveDays.Count count = leaveDays.forStaff(me, request.fromDate(), request.toDate(), request.halfDay());
        check(me, request.leaveType(), request.fromDate(), request.toDate(), request.halfDay(), count);

        LeaveRequest saved = requests.save(LeaveRequest.forStaff(me, request.leaveType(), request.fromDate(),
                request.toDate(), request.halfDay(), count.days(), request.reason().trim(), currentUser.id()));
        log.info("Leave {} asked for by staff {}", saved.getId(), me.getId());
        if (nobodyElseDecides()) {
            // The only head: nobody else could approve it, so it is recorded now, and marked as such.
            markLeave(saved, currentUser.id());
            saved.recordBySelf(currentUser.id(), clock.now());
            log.info("Leave {} recorded by the only person who could approve it", saved.getId());
            return detail(requests.save(saved));
        }
        events.publishEvent(new SystemEvents.StaffLeaveRequested(TenantContext.require(), saved.getId(),
                saved.getUuid(), currentUser.id(), me.fullName(), dates(saved), saved.getLeaveType().label()));
        return detail(saved);
    }

    /** Your requests, newest first, and the days taken this year. */
    @Transactional(readOnly = true)
    public MyLeave mine() {
        Staff me = myStaff();
        List<LeaveRequest> all = requests.findForStaff(me.getId());

        LocalDate today = clock.today();
        AcademicSession session = sessions.findByCurrentTrue().orElse(null);
        LocalDate yearFrom = session != null ? session.getStartDate() : today.withDayOfYear(1);
        LocalDate yearTo = session != null ? session.getEndDate() : today.withDayOfYear(today.lengthOfYear());
        String yearLabel = session != null ? session.getName() : String.valueOf(today.getYear());

        Map<LeaveType, BigDecimal> taken = new EnumMap<>(LeaveType.class);
        for (LeaveRequest r : all) {
            if (r.getStatus() != LeaveStatus.APPROVED || r.getFromDate().isAfter(yearTo) || r.lastDay().isBefore(yearFrom)) {
                continue;
            }
            BigDecimal days = r.getCutShortOn() == null ? r.getDays()
                    : leaveDays.forStaff(me, r.getFromDate(), r.getCutShortOn(), r.isHalfDay()).days();
            taken.merge(r.getLeaveType(), days, BigDecimal::add);
        }
        List<MyLeave.Taken> totals = taken.entrySet().stream()
                .map(e -> new MyLeave.Taken(e.getKey(), days(e.getValue()))).toList();
        return new MyLeave(all.stream().map(this::detail).toList(), totals, yearLabel, yearFrom, yearTo);
    }

    /**
     * Withdraws your request while it waits, or calls off approved leave:
     * before it starts, all of it; once under way, from tomorrow. The days
     * taken back are no longer "Leave" in staff attendance.
     */
    @Transactional
    public LeaveDetail cancel(UUID id) {
        LeaveRequest request = find(id);
        Staff me = myStaff();
        if (!request.getStaff().getId().equals(me.getId())) {
            throw ResourceNotFoundException.of("Leave request", id);
        }
        LocalDate today = clock.today();
        switch (request.getStatus()) {
            case REQUESTED -> request.cancel();
            case APPROVED -> {
                // Today and the days before it have been taken; only days from tomorrow can be given back.
                if (!request.lastDay().isAfter(today)) {
                    throw new BusinessRuleException("This leave has already been taken, so there is nothing left to call off");
                }
                LocalDate firstReturned = request.getFromDate().isAfter(today) ? request.getFromDate() : today.plusDays(1);
                takeBack(request, firstReturned, request.lastDay());
                if (request.getFromDate().isAfter(today)) {
                    request.cancel();
                } else {
                    request.cutShort(today);
                }
                // Recorded by themselves: there is nobody else to tell.
                if (!request.isSelfRecorded()) {
                    events.publishEvent(new SystemEvents.LeaveCancelled(TenantContext.require(), request.getId(),
                            request.getUuid(), request.getDecidedBy(), me.fullName(), dates(request.getFromDate(),
                            request.getToDate(), request.isHalfDay()), false));
                }
            }
            default -> throw new BusinessRuleException("This request is already %s"
                    .formatted(request.getStatus().name().toLowerCase()));
        }
        return detail(requests.save(request));
    }

    // =====================================================================
    // Deciding: leave:approve
    // =====================================================================

    /** Staff requests of a status (waiting ones when none is given), each with its clash. Never the reason. */
    @Transactional(readOnly = true)
    public List<LeaveSummary> list(LeaveStatus status) {
        // An admin in a school with a principal decides nothing, so sees no list (owner, 2026-12-07).
        if (!decider.decidesSchoolLeave()) {
            return List.of();
        }
        Set<LeaveStatus> statuses = status == null ? EnumSet.of(LeaveStatus.REQUESTED) : EnumSet.of(status);
        List<LeaveRequest> rows = requests.findStaffByStatuses(statuses);
        if (status != LeaveStatus.REQUESTED && status != null) {
            rows = rows.reversed();
        }
        return rows.stream().map(this::summary).toList();
    }

    /** A request with its reason: for whoever decides, or for the person who asked. */
    @Transactional(readOnly = true)
    public LeaveDetail get(UUID id) {
        LeaveRequest request = find(id);
        if (!decider.decidesSchoolLeave() && !isMine(request)) {
            throw ResourceNotFoundException.of("Leave request", id);
        }
        return detail(request);
    }

    /**
     * Approves a request and marks each of its working days "Leave" in staff
     * attendance. A day already showing them at school is left as it is.
     */
    @Transactional
    public LeaveDetail approve(UUID id) {
        LeaveRequest request = waiting(id);
        refuseOwn(request);
        Long by = currentUser.id();
        markLeave(request, by);
        request.approve(by, clock.now());
        log.info("Leave {} approved", request.getId());
        publishDecision(request, true);
        return detail(requests.save(request));
    }

    @Transactional
    public LeaveDetail reject(UUID id, String note) {
        LeaveRequest request = waiting(id);
        refuseOwn(request);
        request.reject(currentUser.id(), clock.now(), note.trim());
        publishDecision(request, false);
        return detail(requests.save(request));
    }

    // =====================================================================

    /** Each working day of the request becomes "Leave" in staff attendance; a day showing them at school stays. */
    private void markLeave(LeaveRequest request, Long by) {
        Staff staff = request.getStaff();
        String remarks = "Approved leave (%s%s)".formatted(request.getLeaveType().label(),
                request.isHalfDay() ? ", half day" : "");
        for (LocalDate day : leaveDays.forStaff(staff, request.getFromDate(), request.getToDate(),
                request.isHalfDay()).working()) {
            StaffAttendance row = attendance.findByStaffIdAndAttendanceDate(staff.getId(), day).orElse(null);
            if (row == null) {
                row = new StaffAttendance(staff, day, StaffAttendanceStatus.LEAVE, AttendanceSource.LEAVE, by);
            } else if (row.getStatus().isAtSchool()) {
                continue;
            }
            row.markLeave(remarks, by);
            attendance.save(row);
        }
    }

    /**
     * Whether nobody but the signed-in person could approve their leave: no
     * other principal and no other administrator. Then their own leave is
     * recorded straight away rather than waiting for ever (owner decision).
     */
    private boolean nobodyElseDecides() {
        return audiences.leaveDeciders(currentUser.id()).userIds().isEmpty();
    }

    /** What would stop a request: the rules, in the order someone filling in the form meets them. */
    private void check(Staff me, LeaveType type, LocalDate from, LocalDate to, boolean halfDay, LeaveDays.Count count) {
        if (me.getStatus() != StaffStatus.ACTIVE) {
            throw new BusinessRuleException("Only active staff can ask for leave");
        }
        if (type != null && !type.allowedFor(LeaveKind.STAFF)) {
            throw new BusinessRuleException("%s leave is for students".formatted(type.label()));
        }
        if (to.isBefore(from)) {
            throw new BusinessRuleException("The last day cannot be before the first day");
        }
        if (halfDay && !from.equals(to)) {
            throw new BusinessRuleException("A half day is for a single date");
        }
        if (from.plusDays(MAX_SPAN_DAYS).isBefore(to.plusDays(1))) {
            throw new BusinessRuleException("Ask for at most %d days at a time".formatted(MAX_SPAN_DAYS));
        }
        LocalDate today = clock.today();
        if (type != null && from.isBefore(today)) {
            if (!type.mayBeBackdated()) {
                throw new BusinessRuleException("%s leave starts today or later; only sick leave can be asked for afterwards"
                        .formatted(type.label()));
            }
            if (from.isBefore(today.minusDays(SICK_DAYS_BACK))) {
                throw new BusinessRuleException("Sick leave can be asked for up to %d days back".formatted(SICK_DAYS_BACK));
            }
        }
        if (count.days().signum() == 0) {
            throw new BusinessRuleException("Those dates are all weekly offs or holidays, so there is nothing to ask for");
        }
        for (LeaveRequest other : requests.findLiveStaffTouching(from, to)) {
            if (other.getStaff().getId().equals(me.getId()) && !other.lastDay().isBefore(from)) {
                LocalDate first = other.getFromDate().isAfter(from) ? other.getFromDate() : from;
                throw new BusinessRuleException("You already have leave %s on %s"
                        .formatted(other.getStatus() == LeaveStatus.APPROVED ? "approved" : "asked for",
                                first.format(DAY_MONTH)));
            }
        }
    }

    /** The staff record linked to the signed-in login: whose leave this is. */
    private Staff myStaff() {
        Long me = currentUser.id();
        return (me == null ? java.util.Optional.<Staff>empty() : staffRepository.findByUserId(me))
                .filter(s -> s.getDeletedAt() == null)
                .orElseThrow(() -> new BusinessRuleException(
                        "Your login is not linked to a staff record, so leave cannot be asked for here"));
    }

    private boolean isMine(LeaveRequest request) {
        User user = request.getStaff().getUser();
        Long me = currentUser.id();
        return user != null && me != null && me.equals(user.getId());
    }

    private void refuseOwn(LeaveRequest request) {
        if (isMine(request)) {
            throw new BusinessRuleException("This is your own leave; someone else must decide on it");
        }
    }

    private LeaveRequest find(UUID id) {
        return requests.findByUuid(id)
                .filter(r -> r.getKind() == LeaveKind.STAFF)
                .orElseThrow(() -> ResourceNotFoundException.of("Leave request", id));
    }

    private LeaveRequest waiting(UUID id) {
        LeaveRequest request = find(id);
        // Only whoever decides the school's leave; to anyone else it does not exist (owner, 2026-12-07).
        if (!decider.decidesSchoolLeave()) {
            throw ResourceNotFoundException.of("Leave request", id);
        }
        if (request.getStatus() != LeaveStatus.REQUESTED) {
            throw new BusinessRuleException("This request is already %s".formatted(request.getStatus().name().toLowerCase()));
        }
        return request;
    }

    /** Days marked "Leave" by this request, from {@code from} to {@code to}, are no longer leave. */
    private void takeBack(LeaveRequest request, LocalDate from, LocalDate to) {
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            attendance.findByStaffIdAndAttendanceDate(request.getStaff().getId(), day)
                    .filter(row -> row.getSource() == AttendanceSource.LEAVE && row.getStatus() == StaffAttendanceStatus.LEAVE)
                    .ifPresent(attendance::delete);
        }
    }

    private void publishDecision(LeaveRequest request, boolean approved) {
        events.publishEvent(new SystemEvents.StaffLeaveDecided(TenantContext.require(), request.getId(),
                request.getRequestedBy(), approved, dates(request), request.getDecisionNote()));
    }

    private LeaveSummary summary(LeaveRequest request) {
        Staff staff = request.getStaff();
        LeaveSummary.Clash clash = request.getStatus() == LeaveStatus.REQUESTED ? clash(request) : null;
        return new LeaveSummary(request.getUuid(), request.getKind(), request.getStatus(), staff.getUuid(), null,
                staff.fullName(), staff.getDesignation(), staff.getStaffType(),
                ImageUpload.apiPath("/staff/" + staff.getUuid() + "/photo", staff.getPhotoUrl()),
                request.getLeaveType(), request.getFromDate(), request.getToDate(), request.isHalfDay(),
                days(request.getDays()), request.getCutShortOn(),
                request.getCreatedAt(), clash, isMine(request), false, request.isSelfRecorded());
    }

    private LeaveDetail detail(LeaveRequest request) {
        String decidedBy = request.getDecidedBy() == null ? null
                : users.findById(request.getDecidedBy()).map(User::fullName).orElse(null);
        return new LeaveDetail(summary(request), request.getReason(), request.getDecisionNote(), decidedBy,
                request.getDecidedAt());
    }

    /**
     * The busiest of a request's working days: how many others like them --
     * teachers for a teacher, other staff otherwise -- are already on
     * approved leave that day. Null when nobody is.
     */
    private LeaveSummary.Clash clash(LeaveRequest request) {
        Staff staff = request.getStaff();
        boolean teaching = staff.getStaffType() == StaffType.TEACHING;
        List<LeaveRequest> others = new ArrayList<>();
        for (LeaveRequest other : requests.findLiveStaffTouching(request.getFromDate(), request.getToDate())) {
            if (other.getStatus() == LeaveStatus.APPROVED && !other.getStaff().getId().equals(staff.getId())
                    && (other.getStaff().getStaffType() == StaffType.TEACHING) == teaching) {
                others.add(other);
            }
        }
        LeaveSummary.Clash busiest = null;
        for (LocalDate day : leaveDays.forStaff(staff, request.getFromDate(), request.getToDate(), false).working()) {
            int count = (int) others.stream()
                    .filter(o -> !o.getFromDate().isAfter(day) && !o.lastDay().isBefore(day))
                    .map(o -> o.getStaff().getId()).distinct().count();
            if (count > 0 && (busiest == null || count > busiest.others())) {
                busiest = new LeaveSummary.Clash(day, count, teaching, null);
            }
        }
        return busiest;
    }

    /** "3", "0.5", "10": a day count as people write it. */
    private static String days(BigDecimal days) {
        return days.stripTrailingZeros().toPlainString();
    }

    private static String dates(LeaveRequest request) {
        return dates(request.getFromDate(), request.getToDate(), request.isHalfDay());
    }

    /** "3 Nov 2026", "3 Nov 2026 (half day)", "3–5 Nov 2026", "30 Nov – 2 Dec 2026". */
    public static String dates(LocalDate from, LocalDate to, boolean halfDay) {
        if (from.equals(to)) {
            return from.format(DAY_MONTH_YEAR) + (halfDay ? " (half day)" : "");
        }
        if (from.getYear() == to.getYear() && from.getMonth() == to.getMonth()) {
            return from.getDayOfMonth() + "–" + to.format(DAY_MONTH_YEAR);
        }
        return (from.getYear() == to.getYear() ? from.format(DAY_MONTH) : from.format(DAY_MONTH_YEAR))
                + " – " + to.format(DAY_MONTH_YEAR);
    }
}

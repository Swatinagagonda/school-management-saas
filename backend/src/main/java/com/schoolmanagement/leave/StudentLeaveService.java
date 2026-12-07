package com.schoolmanagement.leave;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.attendance.AttendanceRecord;
import com.schoolmanagement.attendance.AttendanceRecordRepository;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.StudentLeaveCalendar;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.common.storage.ImageUpload;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.leave.dto.AskLeaveRequest;
import com.schoolmanagement.leave.dto.LeaveDetail;
import com.schoolmanagement.leave.dto.LeavePreview;
import com.schoolmanagement.leave.dto.LeavePreviewRequest;
import com.schoolmanagement.leave.dto.LeaveSummary;
import com.schoolmanagement.leave.dto.StudentLeaveBoard;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.portal.PortalAccessResolver;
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
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Student leave: a parent asks in the portal, the class teacher decides.
 *
 * <p><b>Who decides.</b> The class teacher of the section the child was in
 * when asked. When the section has no class teacher, the class teacher has
 * no login or has left, or is on approved leave today, the request is
 * rerouted: anyone with leave:approve decides (the principal, or the school
 * admin). This is worked out each time, so a class teacher who goes on
 * leave after the parent asked hands it over, and takes it back on return.
 *
 * <p><b>What approval does.</b> A register cannot be marked for a day that
 * has not come, and a register with anyone in it counts as taken, so leave
 * is not written ahead. Days already taken in the child's class become
 * Excused now (a day they were at school stays as it is); later days show
 * the child as Excused when the teacher opens the register
 * ({@link StudentLeaveCalendar}). Excused is not an absence, so no absence
 * message goes to the family, and it counts on neither side of the
 * percentage.
 *
 * <p><b>Calling off.</b> As for staff: withdrawn while waiting; approved
 * leave called off entirely before it starts, or from tomorrow once under
 * way. Days already marked Excused stay as they are.
 */
@Service
public class StudentLeaveService implements StudentLeaveCalendar {

    private static final Logger log = LoggerFactory.getLogger(StudentLeaveService.class);

    /** How far back sick leave may be asked for a child. */
    static final int SICK_DAYS_BACK = 3;

    /** The longest single request, in calendar days. */
    static final int MAX_SPAN_DAYS = 30;

    private static final String REMARK = "Approved leave";
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM");

    private final LeaveRequestRepository requests;
    private final PortalAccessResolver portal;
    private final EnrollmentRepository enrollments;
    private final AcademicStructureService academics;
    private final SectionRepository sections;
    private final StaffRepository staffRepository;
    private final AttendanceRecordRepository register;
    private final LeaveDays leaveDays;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final ApplicationEventPublisher events;
    /** Who decides when the class teacher is away (owner, 2026-12-07): the principal; an admin only where there is none. */
    private final LeaveDecider decider;

    public StudentLeaveService(LeaveRequestRepository requests,
                               PortalAccessResolver portal,
                               EnrollmentRepository enrollments,
                               AcademicStructureService academics,
                               SectionRepository sections,
                               StaffRepository staffRepository,
                               AttendanceRecordRepository register,
                               LeaveDays leaveDays,
                               UserRepository users,
                               CurrentUser currentUser,
                               SchoolClock clock,
                               ApplicationEventPublisher events,
                               LeaveDecider decider) {
        this.requests = requests;
        this.portal = portal;
        this.enrollments = enrollments;
        this.academics = academics;
        this.sections = sections;
        this.staffRepository = staffRepository;
        this.register = register;
        this.leaveDays = leaveDays;
        this.users = users;
        this.currentUser = currentUser;
        this.clock = clock;
        this.events = events;
        this.decider = decider;
    }

    // =====================================================================
    // The parent, in the portal
    // =====================================================================

    @Transactional(readOnly = true)
    public LeavePreview preview(UUID childId, LeavePreviewRequest request) {
        Student child = portal.child(childId).getStudent();
        Section section = sectionOf(child);
        LocalDate to = request.toDate().isBefore(request.fromDate()) ? request.fromDate() : request.toDate();
        LeaveDays.Count count = leaveDays.forSection(section, request.fromDate(), to);
        String problem;
        try {
            check(child, request.leaveType(), request.fromDate(), request.toDate(), request.halfDay(), count);
            problem = null;
        } catch (BusinessRuleException refused) {
            problem = refused.getMessage();
        }
        return new LeavePreview(days(count.days()),
                count.skipped().stream().map(s -> new LeavePreview.SkippedDay(s.date(), s.why())).toList(),
                problem, false);
    }

    @Transactional
    public LeaveDetail ask(UUID childId, AskLeaveRequest request) {
        Student child = portal.child(childId).getStudent();
        Section section = sectionOf(child);
        LeaveDays.Count count = leaveDays.forSection(section, request.fromDate(), request.toDate());
        check(child, request.leaveType(), request.fromDate(), request.toDate(), request.halfDay(), count);

        LeaveRequest saved = requests.save(LeaveRequest.forStudent(child, section, request.leaveType(),
                request.fromDate(), request.toDate(), count.days(), request.reason().trim(), currentUser.id()));
        log.info("Leave {} asked for student {}", saved.getId(), child.getId());
        Staff teacher = classTeacherIfHere(section);
        events.publishEvent(new SystemEvents.StudentLeaveRequested(TenantContext.require(), saved.getId(),
                saved.getUuid(), teacher == null ? null : teacher.getUser().getId(), child.fullName(),
                section.displayName(), dates(saved), saved.getLeaveType().label()));
        return detail(saved);
    }

    /** One child's requests, newest first, with the reasons the family gave. */
    @Transactional(readOnly = true)
    public List<LeaveDetail> forChild(UUID childId) {
        Student child = portal.child(childId).getStudent();
        return requests.findForStudent(child.getId()).stream().map(this::detail).toList();
    }

    /** Withdraws a waiting request, or calls off approved leave: before it starts, all of it; once under way, from tomorrow. */
    @Transactional
    public LeaveDetail cancel(UUID childId, UUID leaveId) {
        Student child = portal.child(childId).getStudent();
        LeaveRequest request = find(leaveId);
        if (!request.getStudent().getId().equals(child.getId())) {
            throw ResourceNotFoundException.of("Leave request", leaveId);
        }
        LocalDate today = clock.today();
        switch (request.getStatus()) {
            case REQUESTED -> request.cancel();
            case APPROVED -> {
                if (!request.lastDay().isAfter(today)) {
                    throw new BusinessRuleException("This leave has already been taken, so there is nothing left to call off");
                }
                if (request.getFromDate().isAfter(today)) {
                    request.cancel();
                } else {
                    // Today and before stay Excused; later days were never written, so nothing to take back.
                    request.cutShort(today);
                }
                events.publishEvent(new SystemEvents.LeaveCancelled(TenantContext.require(), request.getId(),
                        request.getUuid(), request.getDecidedBy(), child.fullName(),
                        dates(request), true));
            }
            default -> throw new BusinessRuleException("This request is already %s"
                    .formatted(request.getStatus().name().toLowerCase()));
        }
        return detail(requests.save(request));
    }

    // =====================================================================
    // Deciding: the class teacher, or the principal while they are away
    // =====================================================================

    /**
     * The requests the caller decides, waiting ones by default, with the
     * classes they are class teacher of (so a class teacher's dashboard card
     * shows even when nothing waits). Never the reason.
     */
    @Transactional(readOnly = true)
    public StudentLeaveBoard board(LeaveStatus status) {
        Set<LeaveStatus> statuses = status == null ? EnumSet.of(LeaveStatus.REQUESTED) : EnumSet.of(status);
        LocalDate today = clock.today();
        Staff me = myStaff();
        List<String> classes = me == null ? List.of()
                : sections.findAllByClassTeacherIdAndDeletedAtIsNull(me.getId()).stream().map(Section::displayName).toList();

        List<LeaveRequest> rows = requests.findStudentByStatuses(statuses).stream()
                .filter(r -> status == null || status == LeaveStatus.REQUESTED ? decides(r, today) : sees(r, me))
                .toList();
        if (status != null && status != LeaveStatus.REQUESTED) {
            rows = rows.reversed();
        }
        return new StudentLeaveBoard(classes, rows.stream().map(r -> summary(r, today)).toList());
    }

    /** A request with its reason: for whoever decides it, or saw it decided, or the parent who asked. */
    @Transactional(readOnly = true)
    public LeaveDetail get(UUID id) {
        LeaveRequest request = find(id);
        if (!decides(request, clock.today()) && !sees(request, myStaff()) && !askedByMe(request)) {
            throw ResourceNotFoundException.of("Leave request", id);
        }
        return detail(request);
    }

    /**
     * Approves: days already taken in the child's class become Excused now
     * (unless the child was there); later days show Excused on the register.
     */
    @Transactional
    public LeaveDetail approve(UUID id) {
        LeaveRequest request = waiting(id);
        Student child = request.getStudent();
        Section section = request.getSection();
        Long by = currentUser.id();
        LocalDate today = clock.today();
        AcademicSession session = academics.requireCurrentSession();

        LocalDate end = request.getToDate().isAfter(today) ? today : request.getToDate();
        if (section != null && !request.getFromDate().isAfter(end)) {
            for (LocalDate day : leaveDays.forSection(section, request.getFromDate(), end).working()) {
                AttendanceRecord record = register.findForStudentsOn(List.of(child.getId()), day).stream()
                        .findFirst().orElse(null);
                if (record == null) {
                    // A register not yet taken that day: the teacher will see the child as Excused when it is.
                    if (!register.registerTaken(section.getId(), day)) {
                        continue;
                    }
                    record = new AttendanceRecord(child, section, session, day, AttendanceStatus.EXCUSED);
                    record.setRemarks(REMARK);
                    record.setMarkedBy(by);
                } else if (record.getStatus() == AttendanceStatus.PRESENT || record.getStatus() == AttendanceStatus.LATE
                        || record.getStatus() == AttendanceStatus.HALF_DAY) {
                    continue;
                } else {
                    record.remark(AttendanceStatus.EXCUSED, REMARK, record.getSection(), by);
                }
                register.save(record);
            }
        }
        request.approve(by, clock.now());
        log.info("Student leave {} approved", request.getId());
        publishDecision(request, true);
        return detail(requests.save(request));
    }

    @Transactional
    public LeaveDetail reject(UUID id, String note) {
        LeaveRequest request = waiting(id);
        request.reject(currentUser.id(), clock.now(), note.trim());
        publishDecision(request, false);
        return detail(requests.save(request));
    }

    // =====================================================================
    // The register asks: who is on approved leave that day?
    // =====================================================================

    @Override
    @Transactional(readOnly = true)
    public Set<Long> onLeave(Collection<Long> studentIds, LocalDate day) {
        if (studentIds.isEmpty()) {
            return Set.of();
        }
        return requests.findApprovedStudentOn(studentIds, day).stream()
                .map(r -> r.getStudent().getId()).collect(Collectors.toCollection(HashSet::new));
    }

    // =====================================================================

    private void check(Student child, LeaveType type, LocalDate from, LocalDate to, boolean halfDay, LeaveDays.Count count) {
        if (type != null && !type.allowedFor(LeaveKind.STUDENT)) {
            throw new BusinessRuleException("%s leave is for staff".formatted(type.label()));
        }
        if (halfDay) {
            throw new BusinessRuleException("A child's leave is for whole days: the register is taken once a day");
        }
        if (to.isBefore(from)) {
            throw new BusinessRuleException("The last day cannot be before the first day");
        }
        if (from.plusDays(MAX_SPAN_DAYS).isBefore(to.plusDays(1))) {
            throw new BusinessRuleException("Ask for at most %d days at a time".formatted(MAX_SPAN_DAYS));
        }
        LocalDate today = clock.today();
        if (type != null && from.isBefore(today)) {
            if (!type.mayBeBackdated()) {
                throw new BusinessRuleException("%s leave starts today or later; only sick leave can be asked for afterwards"
                        .formatted(type == LeaveType.FAMILY ? "Family event" : type.label()));
            }
            if (from.isBefore(today.minusDays(SICK_DAYS_BACK))) {
                throw new BusinessRuleException("Sick leave can be asked for up to %d days back".formatted(SICK_DAYS_BACK));
            }
        }
        if (count.days().signum() == 0) {
            throw new BusinessRuleException("Those dates are all weekly offs or holidays, so there is nothing to ask for");
        }
        for (LeaveRequest other : requests.findLiveStudentTouching(from, to)) {
            if (other.getStudent().getId().equals(child.getId()) && !other.lastDay().isBefore(from)) {
                LocalDate first = other.getFromDate().isAfter(from) ? other.getFromDate() : from;
                throw new BusinessRuleException("%s already has leave %s on %s".formatted(child.getFirstName(),
                        other.getStatus() == LeaveStatus.APPROVED ? "approved" : "asked for", first.format(DAY_MONTH)));
            }
        }
    }

    /** The child's class this session: whose class teacher decides. */
    private Section sectionOf(Student child) {
        AcademicSession session = academics.requireCurrentSession();
        return enrollments.findByStudentIdAndSessionId(child.getId(), session.getId())
                .map(Enrollment::getSection)
                .orElseThrow(() -> new BusinessRuleException(
                        "%s is not in a class this session, so the school cannot take a leave request yet"
                                .formatted(child.getFirstName())));
    }

    /** The class teacher, when there is one who can decide today; null when the request goes to the principal. */
    private Staff classTeacherIfHere(Section section) {
        Staff teacher = section == null ? null : section.getClassTeacher();
        if (teacher == null || teacher.getUser() == null || teacher.getDeletedAt() != null
                || teacher.getStatus() != StaffStatus.ACTIVE) {
            return null;
        }
        return requests.isStaffOnLeave(teacher.getId(), clock.today()) ? null : teacher;
    }

    /** Whether the signed-in person decides this request today. */
    private boolean decides(LeaveRequest request, LocalDate today) {
        Staff teacher = classTeacherIfHere(request.getSection());
        Long me = currentUser.id();
        return teacher != null
                ? me != null && me.equals(teacher.getUser().getId())
                : decider.decidesSchoolLeave();
    }

    /** Whether the signed-in person may look at it: its class teacher, or anyone who decides staff leave. */
    private boolean sees(LeaveRequest request, Staff me) {
        Section section = request.getSection();
        boolean myClass = me != null && section != null && section.getClassTeacher() != null
                && section.getClassTeacher().getId().equals(me.getId());
        return myClass || decider.decidesSchoolLeave();
    }

    private boolean askedByMe(LeaveRequest request) {
        Long me = currentUser.id();
        return me != null && me.equals(request.getRequestedBy());
    }

    private Staff myStaff() {
        Long me = currentUser.id();
        return me == null ? null : staffRepository.findByUserId(me).filter(s -> s.getDeletedAt() == null).orElse(null);
    }

    private LeaveRequest find(UUID id) {
        return requests.findByUuid(id)
                .filter(r -> r.getKind() == LeaveKind.STUDENT)
                .orElseThrow(() -> ResourceNotFoundException.of("Leave request", id));
    }

    /** A waiting request the caller decides. Anyone else is told it does not exist. */
    private LeaveRequest waiting(UUID id) {
        LeaveRequest request = find(id);
        if (!decides(request, clock.today())) {
            throw ResourceNotFoundException.of("Leave request", id);
        }
        if (request.getStatus() != LeaveStatus.REQUESTED) {
            throw new BusinessRuleException("This request is already %s".formatted(request.getStatus().name().toLowerCase()));
        }
        return request;
    }

    private void publishDecision(LeaveRequest request, boolean approved) {
        Student child = request.getStudent();
        events.publishEvent(new SystemEvents.StudentLeaveDecided(TenantContext.require(), request.getId(),
                request.getRequestedBy(), child.getUuid(), child.fullName(), approved, dates(request),
                request.getDecisionNote()));
    }

    private LeaveSummary summary(LeaveRequest request, LocalDate today) {
        Student child = request.getStudent();
        Section section = request.getSection();
        boolean rerouted = request.getStatus() == LeaveStatus.REQUESTED && classTeacherIfHere(section) == null;
        return new LeaveSummary(request.getUuid(), request.getKind(), request.getStatus(), null, child.getUuid(),
                child.fullName(), section == null ? null : section.displayName(), null,
                ImageUpload.apiPath("/students/" + child.getUuid() + "/photo", child.getPhotoUrl()),
                request.getLeaveType(), request.getFromDate(), request.getToDate(), false,
                days(request.getDays()), request.getCutShortOn(), request.getCreatedAt(),
                request.getStatus() == LeaveStatus.REQUESTED ? clash(request) : null, askedByMe(request), rerouted, false);
    }

    private LeaveDetail detail(LeaveRequest request) {
        String decidedBy = request.getDecidedBy() == null ? null
                : users.findById(request.getDecidedBy()).map(User::fullName).orElse(null);
        return new LeaveDetail(summary(request, clock.today()), request.getReason(), request.getDecisionNote(),
                decidedBy, request.getDecidedAt());
    }

    /** The busiest of its school days: how many others in the same class are already on approved leave. */
    private LeaveSummary.Clash clash(LeaveRequest request) {
        Section section = request.getSection();
        if (section == null) {
            return null;
        }
        List<LeaveRequest> others = new ArrayList<>();
        for (LeaveRequest other : requests.findLiveStudentTouching(request.getFromDate(), request.getToDate())) {
            if (other.getStatus() == LeaveStatus.APPROVED && other.getSection() != null
                    && other.getSection().getId().equals(section.getId())
                    && !other.getStudent().getId().equals(request.getStudent().getId())) {
                others.add(other);
            }
        }
        LeaveSummary.Clash busiest = null;
        for (LocalDate day : leaveDays.forSection(section, request.getFromDate(), request.getToDate()).working()) {
            int count = (int) others.stream()
                    .filter(o -> !o.getFromDate().isAfter(day) && !o.lastDay().isBefore(day))
                    .map(o -> o.getStudent().getId()).distinct().count();
            if (count > 0 && (busiest == null || count > busiest.others())) {
                busiest = new LeaveSummary.Clash(day, count, false, section.displayName());
            }
        }
        return busiest;
    }

    private static String days(BigDecimal days) {
        return days.stripTrailingZeros().toPlainString();
    }

    private static String dates(LeaveRequest request) {
        return LeaveService.dates(request.getFromDate(), request.getToDate(), false);
    }
}

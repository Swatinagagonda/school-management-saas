package com.schoolmanagement.attendance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.attendance.dto.AttendanceRosterEntry;
import com.schoolmanagement.attendance.dto.AttendanceRosterResponse;
import com.schoolmanagement.attendance.dto.AttendanceSummaryResponse;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceResponse;
import com.schoolmanagement.attendance.dto.PendingSectionResponse;
import com.schoolmanagement.attendance.dto.RegisterDayCell;
import com.schoolmanagement.attendance.dto.RegisterResponse;
import com.schoolmanagement.attendance.dto.RegisterRow;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Daily attendance.
 *
 * <p>The highest-frequency write in the product: every section, every morning.
 * Two properties matter more than anything else here.
 *
 * <p><strong>Idempotence (ATT-3).</strong> Teachers re-submit constantly --
 * a child arrives late, the phone loses signal mid-save, someone taps twice.
 * Marking therefore updates in place, keyed on
 * {@code uq_attendance_student_date}, and never inserts a second row for a
 * student and day. The constraint is the guarantee; the service's
 * load-then-branch is the fast path.
 *
 * <p><strong>Section-level authorisation (ATT-9).</strong> Every teacher holds
 * {@code attendance:mark}, so the annotation alone would let any of them mark
 * any register. {@link AttendanceAuthorizer} narrows that to the section they
 * actually own.
 */
@Service
public class AttendanceService {

    private static final Logger log = LoggerFactory.getLogger(AttendanceService.class);

    /** A register spanning more than a term is a mistake or an export, not a screen. */
    /**
     * The longest range a single attendance query may cover.
     *
     * <p>366, not 200, and the extra day is for a leap year: the longest
     * legitimate question is "this whole academic session", and an Indian
     * session runs April to March.
     *
     * <p>200 was chosen for ad-hoc report ranges and never reconciled with
     * the portal, which asks for session-start-to-today on every dashboard.
     * That request grows by a day each day, so it passed all spring and
     * summer and began failing on day 201 -- the 18th of October for a
     * session starting on 1 April. Every parent and student dashboard would
     * then have stayed broken until the next session began in April. The
     * cap is still here to refuse someone asking for a decade of registers;
     * it is no longer shorter than the year the product is built around.
     */
    private static final int MAX_RANGE_DAYS = 366;

    private final AttendanceRecordRepository attendanceRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final SectionRepository sectionRepository;
    private final AcademicStructureService academics;
    private final AttendanceCalendarService calendar;
    private final AttendanceAuthorizer authorizer;

    /**
     * ATT-8. Announces absences; does not know or care who listens.
     *
     * <p>Attendance depends on the shared event vocabulary and on nothing in
     * the notification module. It states a fact and returns; who cares is
     * decided entirely on the other side.
     */
    private final ApplicationEventPublisher events;
    private final StudentLeaveCalendar leave;

    public AttendanceService(AttendanceRecordRepository attendanceRepository,
                             EnrollmentRepository enrollmentRepository,
                             StudentRepository studentRepository,
                             SectionRepository sectionRepository,
                             AcademicStructureService academics,
                             AttendanceCalendarService calendar,
                             AttendanceAuthorizer authorizer,
                             ApplicationEventPublisher events,
                             StudentLeaveCalendar leave) {
        this.attendanceRepository = attendanceRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.sectionRepository = sectionRepository;
        this.academics = academics;
        this.calendar = calendar;
        this.authorizer = authorizer;
        this.events = events;
        this.leave = leave;
    }

    // =====================================================================
    // The marking screen
    // =====================================================================

    /**
     * The register for a section on a date, pre-filled with existing marks.
     *
     * <p>Pre-filling is the whole point: a teacher correcting one child's
     * status must see the other thirty-nine as they already are, not a blank
     * sheet that would wipe them on submit.
     */
    @Transactional(readOnly = true)
    public AttendanceRosterResponse roster(UUID sectionId, LocalDate date) {
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();

        authorizer.requireCanMark(section, session);

        List<Enrollment> enrolled =
                enrollmentRepository.findEnrolledInSection(section.getId(), session.getId());

        Map<Long, AttendanceRecord> existing = new HashMap<>();
        if (!enrolled.isEmpty()) {
            attendanceRepository
                    .findForStudentsOn(enrolled.stream().map(e -> e.getStudent().getId()).toList(), date)
                    .forEach(record -> existing.put(record.getStudent().getId(), record));
        }

        Set<Long> onLeave = enrolled.isEmpty() ? Set.of()
                : leave.onLeave(enrolled.stream().map(e -> e.getStudent().getId()).toList(), date);

        List<AttendanceRosterEntry> entries = enrolled.stream().map(enrollment -> {
            AttendanceRecord record = existing.get(enrollment.getStudent().getId());
            boolean away = onLeave.contains(enrollment.getStudent().getId());
            return new AttendanceRosterEntry(
                    enrollment.getStudent().getUuid(),
                    enrollment.getStudent().getAdmissionNumber(),
                    enrollment.getStudent().fullName(),
                    enrollment.getRollNumber(),
                    // Null when unmarked. NOT defaulted to PRESENT: that would
                    // let an untouched register be submitted as a full house.
                    // Approved leave is the one exception: Excused, which the
                    // teacher can still change.
                    record != null ? record.getStatus() : away ? AttendanceStatus.EXCUSED : null,
                    record != null ? record.getRemarks() : away ? "Approved leave" : null,
                    away);
        }).toList();

        AttendanceCalendarService.Markability markability = calendar.markability(section, date);

        return new AttendanceRosterResponse(
                section.getUuid(),
                section.displayName(),
                date,
                !existing.isEmpty(),
                markability.allowed(),
                markability.reason(),
                markability.overridable() && authorizer.hasAdminOverride(),
                entries);
    }

    // =====================================================================
    // Marking
    // =====================================================================

    /**
     * Records a whole register in one transaction (ATT-1, ATT-3).
     *
     * <p>All or nothing on purpose. A partial save would leave a register
     * where some children are marked and some are not, and no teacher could
     * tell which by looking.
     */
    @Transactional
    public MarkAttendanceResponse mark(MarkAttendanceRequest request) {
        Section section = academics.findSection(request.sectionId());
        AcademicSession session = academics.requireCurrentSession();

        authorizer.requireCanMark(section, session);

        enforceDateRules(section, request.date(), request.override());

        // Only students actually enrolled in THIS section may be marked. This
        // is the check that stops a crafted request writing attendance for a
        // child in another class -- the ids are the caller's, and they cannot
        // be trusted just because the section check passed.
        List<Enrollment> enrolled =
                enrollmentRepository.findEnrolledInSection(section.getId(), session.getId());

        Map<UUID, Student> permitted = new LinkedHashMap<>();
        enrolled.forEach(enrollment ->
                permitted.put(enrollment.getStudent().getUuid(), enrollment.getStudent()));

        if (permitted.isEmpty()) {
            throw new BusinessRuleException(
                    "%s has no enrolled students, so there is no register to mark."
                            .formatted(section.displayName()));
        }

        rejectDuplicateAndForeignStudents(request.records(), permitted, section);

        // Every existing mark for these students on this date, in ONE query.
        // Asking per student would be forty round trips for a forty-child
        // register, on the most frequent write in the product.
        Map<Long, AttendanceRecord> existing = new HashMap<>();
        attendanceRepository
                .findForStudentsOn(permitted.values().stream().map(Student::getId).toList(),
                        request.date())
                .forEach(record -> existing.put(record.getStudent().getId(), record));

        Long markedBy = authorizer.currentUserId();
        int created = 0;
        int updated = 0;
        Map<AttendanceStatus, Integer> tally = new LinkedHashMap<>();

        List<AttendanceRecord> toSave = new ArrayList<>();
        // ATT-8. Only students who were NOT already absent. Re-submitting a
        // register -- which teachers do constantly -- must not tell a guardian
        // the same thing twice, and a correction from PRESENT to ABSENT must
        // tell them once.
        List<Student> newlyAbsent = new ArrayList<>();

        for (StudentAttendanceEntry entry : request.records()) {
            Student student = permitted.get(entry.studentId());
            AttendanceRecord record = existing.get(student.getId());

            boolean wasNotifiable = record != null && record.getStatus().isNotifiableAbsence();

            if (record == null) {
                record = new AttendanceRecord(
                        student, section, session, request.date(), entry.status());
                record.setRemarks(entry.remarks());
                record.setMarkedBy(markedBy);
                created++;
            } else {
                // ATT-3: in place, never a second row.
                record.remark(entry.status(), entry.remarks(), section, markedBy);
                updated++;
            }

            if (entry.status().isNotifiableAbsence() && !wasNotifiable) {
                newlyAbsent.add(student);
            }

            toSave.add(record);
            tally.merge(entry.status(), 1, Integer::sum);
        }

        attendanceRepository.saveAll(toSave);

        log.info("Attendance for section {} on {}: {} created, {} updated",
                section.getId(), request.date(), created, updated);

        // ATT-8, NOT-4. Published here, but not acted on until this
        // transaction COMMITS -- see SystemEventListener. Telling a guardian
        // their child was absent and then rolling the register back is not
        // something an apology fixes.
        if (calendar.settings().isNotifyGuardianOnAbsence()) {
            Long schoolId = section.getSchoolId();
            for (Student student : newlyAbsent) {
                events.publishEvent(new SystemEvents.StudentMarkedAbsent(
                        schoolId, student.getId(), student.getUuid(), student.fullName(),
                        section.displayName(), request.date()));
            }
        }

        // Counts the absences in THIS submission, which is what the teacher
        // just did. Deliberately not newlyAbsent.size(): the screen is
        // reporting the register it saved, not the size of the fan-out.
        int notifiable = (int) request.records().stream()
                .filter(entry -> entry.status().isNotifiableAbsence())
                .count();

        return new MarkAttendanceResponse(
                section.getUuid(), request.date(), created, updated,
                tally.getOrDefault(AttendanceStatus.PRESENT, 0),
                tally.getOrDefault(AttendanceStatus.ABSENT, 0),
                tally.getOrDefault(AttendanceStatus.LATE, 0),
                tally.getOrDefault(AttendanceStatus.HALF_DAY, 0),
                tally.getOrDefault(AttendanceStatus.EXCUSED, 0),
                calendar.settings().isNotifyGuardianOnAbsence() ? notifiable : 0);
    }

    /**
     * ATT-5, with the override path.
     *
     * <p>A future date is refused unconditionally. The other two rules bend
     * for an administrator when the school has enabled overrides.
     */
    private void enforceDateRules(Section section, LocalDate date, boolean overrideRequested) {
        AttendanceCalendarService.Markability markability = calendar.markability(section, date);
        if (markability.allowed()) {
            return;
        }

        if (!markability.overridable()) {
            throw new BusinessRuleException(markability.reason());
        }
        if (!overrideRequested) {
            throw new BusinessRuleException(
                    "%s. Re-submit with override enabled to mark it anyway."
                            .formatted(markability.reason()));
        }
        // An override is a deliberate act by someone accountable for the
        // calendar, not something a teacher can do to bypass the rule.
        if (!authorizer.hasAdminOverride()) {
            throw new AttendanceAuthorizer.AttendanceAccessDeniedException(
                    "Only an administrator may mark attendance on a holiday or non-working day.");
        }
        calendar.requireOverrideAllowed(markability.reason());
    }

    /**
     * Rejects a register that names a student twice, or one who is not in this
     * section.
     *
     * <p>The duplicate check matters because the last entry would silently win
     * and the teacher would never know which status was recorded. The foreign
     * check is a security boundary, not a convenience.
     */
    private void rejectDuplicateAndForeignStudents(List<StudentAttendanceEntry> entries,
                                                   Map<UUID, Student> permitted,
                                                   Section section) {
        Set<UUID> seen = new HashSet<>();

        for (StudentAttendanceEntry entry : entries) {
            if (!seen.add(entry.studentId())) {
                throw new BusinessRuleException(
                        "The same student appears twice in this register");
            }
            if (!permitted.containsKey(entry.studentId())) {
                // Same wording whether the student belongs to another section
                // of this school or does not exist at all. Distinguishing them
                // would confirm the existence of records the caller cannot see.
                throw new BusinessRuleException(
                        "One or more students are not enrolled in %s"
                                .formatted(section.displayName()));
            }
        }
    }

    // =====================================================================
    // The monthly register (ATT-6)
    // =====================================================================

    @Transactional(readOnly = true)
    public RegisterResponse register(UUID sectionId, LocalDate from, LocalDate to) {
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();
        requireSaneRange(from, to);

        List<Enrollment> enrolled =
                enrollmentRepository.findEnrolledInSection(section.getId(), session.getId());

        List<AttendanceRecord> records =
                attendanceRepository.findBySectionBetween(section.getId(), from, to);

        // Pivoted here rather than in SQL: a SQL pivot needs one column per
        // day, so the query would change shape between February and March.
        Map<Long, Map<LocalDate, AttendanceStatus>> byStudent = new HashMap<>();
        for (AttendanceRecord record : records) {
            byStudent
                    .computeIfAbsent(record.getStudent().getId(), key -> new HashMap<>())
                    .put(record.getAttendanceDate(), record.getStatus());
        }

        AttendanceSettings settings = calendar.settings();
        Set<LocalDate> holidays = calendar.holidayDatesBetween(from, to);

        List<LocalDate> dates = from.datesUntil(to.plusDays(1)).toList();
        int schoolDays = (int) dates.stream()
                .filter(date -> settings.isWorkingDay(date.getDayOfWeek()))
                .filter(date -> !holidays.contains(date))
                .count();

        List<RegisterRow> rows = enrolled.stream().map(enrollment -> {
            Student student = enrollment.getStudent();
            Map<LocalDate, AttendanceStatus> marks =
                    byStudent.getOrDefault(student.getId(), Map.of());

            List<RegisterDayCell> cells = dates.stream()
                    .map(date -> new RegisterDayCell(
                            date,
                            marks.get(date),
                            settings.isWorkingDay(date.getDayOfWeek()) && !holidays.contains(date),
                            holidays.contains(date)))
                    .toList();

            Tally tally = Tally.of(marks.values());

            return new RegisterRow(
                    student.getUuid(), student.getAdmissionNumber(), student.fullName(),
                    enrollment.getRollNumber(), cells,
                    tally.present, tally.absent, tally.late, tally.halfDay, tally.excused,
                    tally.counted(), tally.percentage());
        }).toList();

        return new RegisterResponse(
                section.getUuid(), section.displayName(), from, to, dates, rows, schoolDays);
    }

    // =====================================================================
    // Per-student summary (ATT-7)
    // =====================================================================

    @Transactional(readOnly = true)
    public AttendanceSummaryResponse summary(UUID studentId, LocalDate from, LocalDate to) {
        requireSaneRange(from, to);

        Student student = studentRepository.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));

        List<AttendanceRecord> records =
                attendanceRepository.findByStudentBetween(student.getId(), from, to);

        Tally tally = Tally.of(records.stream().map(AttendanceRecord::getStatus).toList());
        BigDecimal minimum = calendar.settings().getMinimumPercentage();

        BigDecimal percentage = new BigDecimal(tally.percentage());

        return new AttendanceSummaryResponse(
                student.getUuid(), student.fullName(), student.getAdmissionNumber(),
                from, to,
                tally.present, tally.absent, tally.late, tally.halfDay, tally.excused,
                tally.counted(), tally.percentage(), minimum.toPlainString(),
                // A student with no records is not "below minimum" -- there is
                // nothing to judge, and flagging them would be noise.
                tally.counted() > 0 && percentage.compareTo(minimum) < 0);
    }

    // =====================================================================
    // Outstanding registers
    // =====================================================================

    /**
     * Every section and whether its register has been taken (ATT: operations).
     *
     * <p>Returns all sections rather than only unmarked ones so the screen can
     * show "14 of 18 taken" instead of a list that silently shrinks as the
     * morning goes on.
     */
    @Transactional(readOnly = true)
    public List<PendingSectionResponse> sectionStatus(LocalDate date) {
        AcademicSession session = academics.requireCurrentSession();

        List<Section> sections = sectionRepository.findAllActive();
        if (sections.isEmpty()) {
            return List.of();
        }

        // Marks per section for the date, in ONE grouped query. Asking per
        // section would be an N+1 on a screen that exists to show every
        // section at once.
        Map<Long, Integer> markedCounts = new HashMap<>();
        for (Object[] row : attendanceRepository.countBySectionOn(date)) {
            markedCounts.put((Long) row[0], ((Number) row[1]).intValue());
        }

        return sections.stream().map(section -> {
            long enrolled =
                    enrollmentRepository.countOccupiedSeats(section.getId(), session.getId());
            int marked = markedCounts.getOrDefault(section.getId(), 0);

            return new PendingSectionResponse(
                    section.getUuid(),
                    section.displayName(),
                    section.getClassTeacher() == null ? null : section.getClassTeacher().fullName(),
                    enrolled,
                    marked > 0,
                    marked);
        }).sorted(Comparator.comparing(PendingSectionResponse::sectionName)).toList();
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private void requireSaneRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessRuleException("The start date must not be after the end date");
        }
        if (from.plusDays(MAX_RANGE_DAYS).isBefore(to)) {
            throw new BusinessRuleException(
                    "A range cannot exceed %d days".formatted(MAX_RANGE_DAYS));
        }
    }

    /**
     * Counts and the weighted percentage.
     *
     * <p>A half day counts 0.5, and EXCUSED is excluded from both numerator
     * and denominator -- an authorised absence should neither reward nor
     * punish. That is why this is a weighted sum and not
     * {@code present / total}.
     */
    private record Tally(int present, int absent, int late, int halfDay, int excused) {

        static Tally of(Iterable<AttendanceStatus> statuses) {
            int present = 0;
            int absent = 0;
            int late = 0;
            int halfDay = 0;
            int excused = 0;

            for (AttendanceStatus status : statuses) {
                switch (status) {
                    case PRESENT -> present++;
                    case ABSENT -> absent++;
                    case LATE -> late++;
                    case HALF_DAY -> halfDay++;
                    case EXCUSED -> excused++;
                }
            }
            return new Tally(present, absent, late, halfDay, excused);
        }

        int counted() {
            return present + absent + late + halfDay;
        }

        String percentage() {
            int denominator = counted();
            if (denominator == 0) {
                return "0.00";
            }
            double earned = present * AttendanceStatus.PRESENT.attendanceWeight()
                    + late * AttendanceStatus.LATE.attendanceWeight()
                    + halfDay * AttendanceStatus.HALF_DAY.attendanceWeight();

            return BigDecimal.valueOf(earned)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP)
                    .toPlainString();
        }
    }
}

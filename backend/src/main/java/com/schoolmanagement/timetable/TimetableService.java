package com.schoolmanagement.timetable;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.assignment.TeacherAssignmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.timetable.dto.TimetableEntryRequest;
import com.schoolmanagement.timetable.dto.TimetableEntryResponse;
import com.schoolmanagement.timetable.dto.TimetableGridResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.List;
import java.util.UUID;

/**
 * The weekly timetable (TTB-2, TTB-3, TTB-4).
 *
 * <h2>Double-booking is caught, not prevented</h2>
 *
 * <p>There is no "is this teacher free?" query before the insert, and adding
 * one would be worse than useless. Two administrators editing two sections at
 * the same moment both read "free", both pass, and both write -- because
 * neither transaction can see the other's uncommitted row. The check would
 * make the bug rarer and therefore harder to find.
 *
 * <p>So the rule lives in {@code uq_teacher_slot}, evaluated by the one
 * component that sees every writer. This service's job is to catch the
 * violation and turn it into a 409 that names the clash.
 *
 * <p>It does read the current occupant of the slot first -- but only to have
 * something to put in that message, never to decide whether to write. The
 * insert is attempted regardless of what the read found, and if the read is
 * stale the database still refuses correctly and the message degrades to
 * "another class". The read has to happen first because a failed flush leaves
 * the persistence context unusable, so the catch block cannot query.
 *
 * <h2>A teacher must already teach the subject</h2>
 *
 * <p>Scheduling someone requires the same {@code (staff, section, subject,
 * session)} assignment that Phase 11 requires before they may enter marks.
 * One source of truth for who teaches what: a timetable that disagreed with
 * the marks authoriser would mean a teacher who is scheduled for a lesson but
 * cannot record its results.
 */
@Service
public class TimetableService {

    private static final Logger log = LoggerFactory.getLogger(TimetableService.class);

    private final TimetableEntryRepository entries;
    private final PeriodSlotService slots;
    private final AcademicStructureService academics;
    private final TeacherAssignmentRepository assignments;
    private final StaffRepository staffRepository;
    private final AttendanceCalendarService calendar;

    public TimetableService(TimetableEntryRepository entries,
                            PeriodSlotService slots,
                            AcademicStructureService academics,
                            TeacherAssignmentRepository assignments,
                            StaffRepository staffRepository,
                            AttendanceCalendarService calendar) {
        this.entries = entries;
        this.slots = slots;
        this.academics = academics;
        this.assignments = assignments;
        this.staffRepository = staffRepository;
        this.calendar = calendar;
    }

    // =====================================================================
    // Grids (TTB-4)
    // =====================================================================

    @Transactional(readOnly = true)
    public TimetableGridResponse forSection(UUID sectionId) {
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();

        List<TimetableEntry> found = entries.findForSection(section.getId(), session.getId());

        return grid(TimetableGridResponse.Scope.SECTION,
                section.getUuid().toString(), section.displayName(), session, found);
    }

    /**
     * The signed-in teacher's own week this school year (owner, 2026-11-18), found from their account,
     * never from an id the browser sends. Someone with no staff record gets "not found".
     */
    @Transactional(readOnly = true)
    public TimetableGridResponse forSignedInTeacher(Long userId) {
        Staff me = staffRepository.findByUserId(userId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", "me"));
        return forTeacher(me.getUuid());
    }

    @Transactional(readOnly = true)
    public TimetableGridResponse forTeacher(UUID staffId) {
        Staff teacher = staffRepository.findByUuid(staffId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", staffId));
        AcademicSession session = academics.requireCurrentSession();

        List<TimetableEntry> found = entries.findForStaff(teacher.getId(), session.getId());

        return grid(TimetableGridResponse.Scope.TEACHER,
                teacher.getUuid().toString(), teacher.fullName(), session, found);
    }

    // =====================================================================
    // Editing (TTB-2)
    // =====================================================================

    @Transactional
    public TimetableEntryResponse create(TimetableEntryRequest request) {
        AcademicSession session = academics.requireCurrentSession();
        Section section = academics.findSection(request.sectionId());
        PeriodSlot slot = slots.find(request.periodSlotId());
        Subject subject = academics.findSubject(request.subjectId());
        DayOfWeek day = DayOfWeek.of(request.dayOfWeek());

        rejectBreakSlot(slot);
        rejectNonWorkingDay(day);
        // The same guard teacher assignment and exam scheduling use: you
        // cannot schedule a subject the class does not study.
        academics.requireSubjectInCurriculum(section.getSchoolClass(), subject);

        TimetableEntry entry = new TimetableEntry(session, section, day, slot, subject);
        entry.setRoom(request.room());
        entry.setStaff(resolveTeacher(request.staffId(), section, subject, session));

        return toResponse(save(entry, session));
    }

    @Transactional
    public TimetableEntryResponse update(UUID id, TimetableEntryRequest request) {
        TimetableEntry entry = find(id);
        AcademicSession session = academics.requireCurrentSession();
        PeriodSlot slot = slots.find(request.periodSlotId());
        Subject subject = academics.findSubject(request.subjectId());
        DayOfWeek day = DayOfWeek.of(request.dayOfWeek());

        rejectBreakSlot(slot);
        rejectNonWorkingDay(day);

        // The section is fixed for the life of an entry: moving a lesson to
        // another class is not an edit, it is a different lesson. The column
        // is updatable = false, and this says why before Hibernate would.
        if (!entry.getSection().getUuid().equals(request.sectionId())) {
            throw new BusinessRuleException(
                    "A lesson cannot be moved to another section. "
                            + "Delete it and add it to the other section instead.");
        }

        academics.requireSubjectInCurriculum(entry.getSection().getSchoolClass(), subject);

        entry.setDayOfWeek(day);
        entry.setPeriodSlot(slot);
        entry.setSubject(subject);
        entry.setRoom(request.room());
        entry.setStaff(resolveTeacher(
                request.staffId(), entry.getSection(), subject, session));

        return toResponse(save(entry, session));
    }

    @Transactional
    public void delete(UUID id) {
        TimetableEntry entry = find(id);
        entries.delete(entry);
        log.info("Deleted timetable entry {}", entry.getId());
    }

    // =====================================================================
    // Internals
    // =====================================================================

    /**
     * Writes the entry, translating the two unique violations into messages.
     *
     * <p>{@code saveAndFlush} rather than {@code save}: the violation has to
     * surface here, inside the try, rather than at commit time where nothing
     * is left to catch it and the caller gets a 500.
     *
     * <p><strong>Nothing touches the EntityManager after the catch.</strong>
     * A failed flush leaves the persistence context unusable -- the entity is
     * still attached with a null identifier, so the next query triggers
     * another flush and dies with {@code AssertionFailure}, burying the real
     * cause. That is why the description of the clash is gathered BEFORE the
     * insert is attempted, and the catch block only formats what it was
     * already handed.
     */
    private TimetableEntry save(TimetableEntry entry, AcademicSession session) {
        // Read for the MESSAGE, not for the decision. Deliberately does not
        // branch on the result: the write is attempted either way and the
        // database decides. Between this read and the insert another
        // transaction may take the slot, in which case the insert still fails
        // correctly and the message falls back to "another class".
        String occupant = describeExistingBooking(entry, session);

        try {
            TimetableEntry saved = entries.saveAndFlush(entry);
            log.info("Scheduled {} for section {} on day {} period {}",
                    saved.getSubject().getName(), saved.getSection().getId(),
                    saved.getDayOfWeek(), saved.getPeriodSlot().getPeriodNumber());
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw explain(entry, occupant, exception);
        }
    }

    /**
     * Who already holds this teacher's slot, in words, or null if nobody does.
     *
     * <p>Runs while the persistence context is still healthy. Returns null for
     * an unstaffed entry, which cannot clash on {@code uq_teacher_slot} at all.
     */
    private String describeExistingBooking(TimetableEntry entry, AcademicSession session) {
        if (!entry.isStaffed()) {
            return null;
        }
        return entries.findTeacherClash(
                        entry.getStaff().getId(), session.getId(),
                        entry.getDayOfWeek(), entry.getPeriodSlot().getId())
                // Re-saving a lesson without moving it is not a clash with
                // itself.
                .filter(other -> !other.getId().equals(entry.getId()))
                .map(other -> "%s (%s)".formatted(
                        other.getSection().displayName(), other.getSubject().getName()))
                .orElse(null);
    }

    /**
     * Turns a constraint violation into something a person can act on.
     *
     * <p>Formats only. It must not query -- see {@link #save}.
     */
    private RuntimeException explain(TimetableEntry entry, String occupant,
                                     DataIntegrityViolationException exception) {
        String detail = String.valueOf(exception.getMostSpecificCause().getMessage());

        if (detail.contains("uq_teacher_slot") && entry.isStaffed()) {
            return new DuplicateResourceException(
                    "%s is already teaching %s on %s at %s"
                            .formatted(entry.getStaff().fullName(),
                                    // Null when another transaction took the
                                    // slot between the read and the insert.
                                    occupant == null ? "another class" : occupant,
                                    entry.day(), entry.getPeriodSlot().displayName()));
        }

        if (detail.contains("uq_timetable_section_slot")) {
            return new DuplicateResourceException(
                    "%s already has a lesson on %s at %s"
                            .formatted(entry.getSection().displayName(),
                                    entry.day(), entry.getPeriodSlot().displayName()));
        }

        return exception;
    }

    private TimetableEntry find(UUID id) {
        return entries.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Timetable entry", id));
    }

    /**
     * Resolves the teacher, requiring the same assignment marks entry requires.
     *
     * <p>Null is a legitimate answer: a school often lays out the week before
     * deciding who takes what.
     */
    private Staff resolveTeacher(UUID staffId, Section section, Subject subject,
                                 AcademicSession session) {
        if (staffId == null) {
            return null;
        }

        Staff teacher = staffRepository.findByUuid(staffId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", staffId));

        if (teacher.getStatus() != StaffStatus.ACTIVE) {
            throw new BusinessRuleException(
                    "%s is not active and cannot be scheduled".formatted(teacher.fullName()));
        }

        boolean assigned = assignments
                .findBySectionIdAndSubjectIdAndSessionId(
                        section.getId(), subject.getId(), session.getId())
                .filter(assignment -> assignment.getStaff().getId().equals(teacher.getId()))
                .isPresent();

        if (!assigned) {
            throw new BusinessRuleException(
                    "%s is not assigned to teach %s to %s this session. Assign them first."
                            .formatted(teacher.fullName(), subject.getName(),
                                    section.displayName()));
        }
        return teacher;
    }

    /**
     * A break is not a lesson slot.
     *
     * <p>Scheduling a subject into morning break is always a mistake, and the
     * grid would render it as a lesson with no way to tell.
     */
    private void rejectBreakSlot(PeriodSlot slot) {
        if (slot.isBreakSlot()) {
            throw new BusinessRuleException(
                    "%s is a break and cannot hold a lesson".formatted(slot.displayName()));
        }
    }

    /**
     * Refuses a day the school does not operate.
     *
     * <p>Reuses the working week already configured for attendance rather than
     * introducing a second, separately-editable copy. Two settings that must
     * agree and can be changed independently will eventually disagree.
     */
    private void rejectNonWorkingDay(DayOfWeek day) {
        if (!calendar.settings().workingDaySet().contains(day)) {
            throw new BusinessRuleException(
                    "%s is not a working day for this school. "
                            .formatted(day)
                            + "Change the working week in attendance settings first.");
        }
    }

    private TimetableGridResponse grid(TimetableGridResponse.Scope scope,
                                       String scopeId, String scopeName,
                                       AcademicSession session,
                                       List<TimetableEntry> found) {
        List<Short> workingDays = calendar.settings().workingDaySet().stream()
                .map(day -> (short) day.getValue())
                .sorted()
                .toList();

        int unstaffed = (int) found.stream().filter(entry -> !entry.isStaffed()).count();

        return new TimetableGridResponse(
                scope, scopeId, scopeName, session.getName(),
                workingDays,
                slots.list(),
                found.stream().map(this::toResponse).toList(),
                unstaffed);
    }

    private TimetableEntryResponse toResponse(TimetableEntry entry) {
        Staff teacher = entry.getStaff();
        PeriodSlot slot = entry.getPeriodSlot();

        return new TimetableEntryResponse(
                entry.getUuid(),
                entry.getSection().getUuid(),
                entry.getSection().displayName(),
                entry.getDayOfWeek(),
                slot.getUuid(),
                slot.displayName(),
                slot.getStartTime(),
                slot.getEndTime(),
                entry.getSubject().getUuid(),
                entry.getSubject().getName(),
                entry.getSubject().getCode(),
                teacher == null ? null : teacher.getUuid(),
                teacher == null ? null : teacher.fullName(),
                entry.getRoom());
    }
}

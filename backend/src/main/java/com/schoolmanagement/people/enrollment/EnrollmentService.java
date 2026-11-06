package com.schoolmanagement.people.enrollment;

import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.people.enrollment.dto.PromotionPlanRequest;
import com.schoolmanagement.people.enrollment.dto.PromotionPlanResult;
import com.schoolmanagement.people.enrollment.dto.PromotionResult;
import com.schoolmanagement.people.enrollment.dto.PromotionRequest;
import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.enrollment.dto.EnrollmentResponse;
import com.schoolmanagement.people.enrollment.dto.TransferRequest;
import com.schoolmanagement.people.enrollment.dto.UpdateEnrollmentStatusRequest;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Places students in sections for the current academic session.
 *
 * <p>The join between the people module and the academics module, and the row
 * every operational feature resolves through: Phase 9 takes attendance against
 * an enrolment, Phase 10 bills against one, Phase 11 records results against
 * one.
 *
 * <p>Two rules are enforced by the database rather than by checks here, because
 * a check in Java is a race under concurrent requests:
 * <ul>
 *   <li>one enrolment per student per session -- {@code uq_enrollments_student_session}</li>
 *   <li>one roll number per section per session -- {@code uq_enrollments_roll_number}</li>
 * </ul>
 * The service checks them anyway so the common case yields a clear message,
 * and translates the constraint violation when two requests race.
 */
@Service
public class EnrollmentService {

    private static final Logger log = LoggerFactory.getLogger(EnrollmentService.class);

    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final AcademicStructureService academics;
    private final AcademicSessionRepository sessionRepository;

    public EnrollmentService(EnrollmentRepository enrollmentRepository,
                             StudentRepository studentRepository,
                             AcademicStructureService academics,
                             AcademicSessionRepository sessionRepository) {
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.academics = academics;
        this.sessionRepository = sessionRepository;
    }

    /**
     * Places the chosen students of one section into a section of next
     * year's session.
     *
     * <p>This year's enrolments are left exactly as they are: the current
     * register, attendance and fees carry on until the school switches
     * session. Next year's enrolment is dated the first day of that session.
     *
     * <p>Each student is handled on their own and the reason for any skip is
     * reported: already placed next year, not in this section any more, or
     * no longer attending. Capacity is checked for the whole group first, so
     * a promotion never half-fills a section and stops.
     */
    @Transactional
    public PromotionResult promote(PromotionRequest request) {
        AcademicSession current = academics.requireCurrentSession();
        AcademicSession target = sessionRepository.findByUuid(request.toSessionId())
                .orElseThrow(() -> ResourceNotFoundException.of("Academic session", request.toSessionId()));
        if (!target.getStartDate().isAfter(current.getStartDate())) {
            throw new BusinessRuleException(
                    "Students can only be promoted into a later session than %s".formatted(current.getName()));
        }

        Section from = academics.findSection(request.fromSectionId());
        Section to = academics.findSection(request.toSectionId());

        java.util.Map<UUID, Enrollment> inSection = new java.util.HashMap<>();
        for (Enrollment e : enrollmentRepository.findEnrolledInSection(from.getId(), current.getId())) {
            inSection.put(e.getStudent().getUuid(), e);
        }

        List<PromotionResult.Skipped> skipped = new java.util.ArrayList<>();
        List<Student> promote = new java.util.ArrayList<>();
        for (UUID studentId : new java.util.LinkedHashSet<>(request.studentIds())) {
            Enrollment now = inSection.get(studentId);
            if (now == null) {
                skipped.add(new PromotionResult.Skipped(studentId, null,
                        "Not enrolled in %s this session".formatted(from.displayName())));
                continue;
            }
            Student student = now.getStudent();
            if (!student.getStatus().isCurrentlyEnrolled()) {
                skipped.add(new PromotionResult.Skipped(studentId, student.fullName(),
                        "Marked %s".formatted(student.getStatus().name().toLowerCase())));
                continue;
            }
            var already = enrollmentRepository.findByStudentIdAndSessionId(student.getId(), target.getId());
            if (already.isPresent()) {
                skipped.add(new PromotionResult.Skipped(studentId, student.fullName(),
                        "Already placed in %s for %s".formatted(
                                already.get().getSection().displayName(), target.getName())));
                continue;
            }
            promote.add(student);
        }

        long occupied = enrollmentRepository.countOccupiedSeats(to.getId(), target.getId());
        if (to.getCapacity() != null && occupied + promote.size() > to.getCapacity()) {
            throw new BusinessRuleException(
                    "%s has room for %d more in %s, and %d students were chosen. Increase its capacity or promote fewer."
                            .formatted(to.displayName(), Math.max(to.getCapacity() - occupied, 0),
                                    target.getName(), promote.size()));
        }

        for (Student student : promote) {
            save(new Enrollment(student, target, to, target.getStartDate()));
        }
        log.info("Promoted {} students from section {} to section {} for session {}",
                promote.size(), from.getId(), to.getId(), target.getId());

        return new PromotionResult(target.getName(), to.displayName(), promote.size(), skipped);
    }

    /**
     * Promotes a section with one choice per student (owner, 2026-11-06): move up into a higher class, keep in
     * the same class (detained), or mark as passed out from the top class. Each placed student gets the roll
     * number chosen for them. This year's places are not changed. A student already placed next year, or not
     * in this section now, is skipped with the reason; everything else is saved together, or nothing is.
     */
    @Transactional
    public PromotionPlanResult promotePlan(PromotionPlanRequest request) {
        AcademicSession current = academics.requireCurrentSession();
        AcademicSession target = sessionRepository.findByUuid(request.toSessionId())
                .orElseThrow(() -> ResourceNotFoundException.of("Academic session", request.toSessionId()));
        if (!target.getStartDate().isAfter(current.getStartDate())) {
            throw new BusinessRuleException(
                    "Students can only be promoted into a later session than %s".formatted(current.getName()));
        }
        Section from = academics.findSection(request.fromSectionId());

        java.util.Map<UUID, Enrollment> inSection = new java.util.HashMap<>();
        for (Enrollment e : enrollmentRepository.findEnrolledInSection(from.getId(), current.getId())) {
            inSection.put(e.getStudent().getUuid(), e);
        }

        List<PromotionResult.Skipped> skipped = new java.util.ArrayList<>();
        java.util.Map<Section, List<PromotionPlanRequest.Choice>> placing = new java.util.LinkedHashMap<>();
        List<Student> passingOut = new java.util.ArrayList<>();
        int movedUp = 0;
        int kept = 0;
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        for (PromotionPlanRequest.Choice choice : request.choices()) {
            if (!seen.add(choice.studentId())) {
                continue;
            }
            Enrollment now = inSection.get(choice.studentId());
            if (now == null) {
                skipped.add(new PromotionResult.Skipped(choice.studentId(), null,
                        "Not enrolled in %s this session".formatted(from.displayName())));
                continue;
            }
            Student student = now.getStudent();
            if (!student.getStatus().isCurrentlyEnrolled()) {
                skipped.add(new PromotionResult.Skipped(choice.studentId(), student.fullName(),
                        "Marked %s".formatted(student.getStatus().name().toLowerCase())));
                continue;
            }
            if (choice.action() == PromotionPlanRequest.Action.PASS_OUT) {
                passingOut.add(student);
                continue;
            }
            var already = enrollmentRepository.findByStudentIdAndSessionId(student.getId(), target.getId());
            if (already.isPresent()) {
                skipped.add(new PromotionResult.Skipped(choice.studentId(), student.fullName(),
                        "Already placed in %s for %s".formatted(already.get().getSection().displayName(), target.getName())));
                continue;
            }
            if (choice.toSectionId() == null) {
                throw new BusinessRuleException("Choose a section for %s".formatted(student.fullName()));
            }
            Section to = academics.findSection(choice.toSectionId());
            boolean sameClass = to.getSchoolClass().getId().equals(from.getSchoolClass().getId());
            if (choice.action() == PromotionPlanRequest.Action.KEEP && !sameClass) {
                throw new BusinessRuleException("%s is kept in %s, so their section must be one of %s's"
                        .formatted(student.fullName(), from.getSchoolClass().getName(), from.getSchoolClass().getName()));
            }
            placing.computeIfAbsent(to, key -> new java.util.ArrayList<>()).add(choice);
            if (choice.action() == PromotionPlanRequest.Action.KEEP) {
                kept++;
            } else {
                movedUp++;
            }
        }

        // Seats and roll numbers, section by section, before anything is saved.
        for (var entry : placing.entrySet()) {
            Section to = entry.getKey();
            List<PromotionPlanRequest.Choice> coming = entry.getValue();
            long occupied = enrollmentRepository.countOccupiedSeats(to.getId(), target.getId());
            if (to.getCapacity() != null && occupied + coming.size() > to.getCapacity()) {
                throw new BusinessRuleException(
                        "%s has room for %d more in %s, and %d students were chosen for it. Increase its capacity or choose another section."
                                .formatted(to.displayName(), Math.max(to.getCapacity() - occupied, 0), target.getName(), coming.size()));
            }
            java.util.Set<String> rolls = new java.util.HashSet<>();
            enrollmentRepository.findEnrolledInSection(to.getId(), target.getId()).stream()
                    .map(Enrollment::getRollNumber).filter(java.util.Objects::nonNull).forEach(rolls::add);
            for (PromotionPlanRequest.Choice choice : coming) {
                String roll = choice.rollNumber() == null || choice.rollNumber().isBlank() ? null : choice.rollNumber().trim();
                if (roll != null && !rolls.add(roll)) {
                    throw new BusinessRuleException("Roll number %s is given twice in %s for %s"
                            .formatted(roll, to.displayName(), target.getName()));
                }
            }
        }

        for (var entry : placing.entrySet()) {
            for (PromotionPlanRequest.Choice choice : entry.getValue()) {
                Enrollment placed = new Enrollment(inSection.get(choice.studentId()).getStudent(), target, entry.getKey(), target.getStartDate());
                placed.setRollNumber(choice.rollNumber() == null || choice.rollNumber().isBlank() ? null : choice.rollNumber().trim());
                save(placed);
            }
        }
        // Passed out: they finished the top class this year. Their place this year stays, so their final
        // results stay with the class; they leave on the year's last day and appear among former students.
        for (Student student : passingOut) {
            student.setStatus(com.schoolmanagement.people.student.StudentStatus.GRADUATED);
            student.setLeft(current.getEndDate(), "Passed out");
            studentRepository.save(student);
        }
        log.info("Promoted section {} into session {}: {} moved up, {} kept, {} passed out, {} skipped",
                from.getId(), target.getId(), movedUp, kept, passingOut.size(), skipped.size());
        return new PromotionPlanResult(target.getName(), movedUp, kept, passingOut.size(), skipped);
    }

    /**
     * Enrols a student into a section for the current session.
     *
     * <p>Capacity is checked here rather than by a constraint: "no more than 40
     * in a section" is a count across rows, which no unique index can express.
     * Two simultaneous requests can therefore both pass the check and take the
     * section one over its limit. That is accepted deliberately -- a register
     * with 41 children is a note for the office, not a corruption, and the
     * alternative is locking the section on every admission.
     */
    @Transactional
    public EnrollmentResponse enrol(EnrollmentRequest request) {
        AcademicSession session = academics.requireCurrentSession();
        Student student = findStudent(request.studentId());
        Section section = academics.findSection(request.sectionId());

        if (!student.getStatus().isCurrentlyEnrolled()) {
            throw new BusinessRuleException(
                    "%s is %s and cannot be enrolled. Reactivate the student first."
                            .formatted(student.fullName(),
                                    student.getStatus().name().toLowerCase()));
        }

        enrollmentRepository.findByStudentIdAndSessionId(student.getId(), session.getId())
                .ifPresent(existing -> {
                    throw new BusinessRuleException(
                            "%s is already enrolled in %s for %s. Transfer them instead."
                                    .formatted(student.fullName(),
                                            existing.getSection().displayName(),
                                            session.getName()));
                });

        long occupied = enrollmentRepository.countOccupiedSeats(section.getId(), session.getId());
        if (!section.canAccept(occupied)) {
            throw new BusinessRuleException(
                    "%s is full (%d of %d). Increase its capacity or choose another section."
                            .formatted(section.displayName(), occupied, section.getCapacity()));
        }

        LocalDate enrolledOn = request.enrolledOn() == null ? LocalDate.now() : request.enrolledOn();
        if (enrolledOn.isAfter(LocalDate.now())) {
            throw new BusinessRuleException("An enrolment cannot be dated in the future");
        }

        Enrollment enrollment = new Enrollment(student, session, section, enrolledOn);
        assignRollNumber(enrollment, section, session, request.rollNumber());

        Enrollment saved = save(enrollment);
        log.info("Enrolled student {} into section {} for session {}",
                student.getId(), section.getId(), session.getId());

        return toResponse(saved);
    }

    /**
     * Moves an enrolment to a different section.
     *
     * <p>Updates the existing row instead of closing it and opening another.
     * It has to: {@code uq_enrollments_student_session} allows a student only
     * one row per session, so a second enrolment would be rejected outright.
     * Attendance and invoices already pointing at this enrolment therefore
     * stay attached to the student, which is what the office expects.
     */
    @Transactional
    public EnrollmentResponse transfer(UUID enrollmentId, TransferRequest request) {
        Enrollment enrollment = find(enrollmentId);
        AcademicSession session = academics.requireCurrentSession();
        Section target = academics.findSection(request.sectionId());

        if (!enrollment.getSession().getId().equals(session.getId())) {
            throw new BusinessRuleException(
                    "Only enrolments in the current session can be transferred");
        }
        if (enrollment.getStatus() != EnrollmentStatus.ENROLLED) {
            throw new BusinessRuleException(
                    "This enrolment is %s and cannot be transferred"
                            .formatted(enrollment.getStatus().name().toLowerCase()));
        }
        if (enrollment.getSection().getId().equals(target.getId())) {
            throw new BusinessRuleException(
                    "The student is already in %s".formatted(target.displayName()));
        }

        long occupied = enrollmentRepository.countOccupiedSeats(target.getId(), session.getId());
        if (!target.canAccept(occupied)) {
            throw new BusinessRuleException(
                    "%s is full (%d of %d). Increase its capacity or choose another section."
                            .formatted(target.displayName(), occupied, target.getCapacity()));
        }

        String from = enrollment.getSection().displayName();
        enrollment.moveTo(target);

        // The old roll number belongs to the old section's numbering and may
        // already be taken in the new one, so it is never carried across
        // silently.
        enrollment.setRollNumber(null);
        assignRollNumber(enrollment, target, session, request.rollNumber());

        Enrollment saved = save(enrollment);
        log.info("Transferred enrolment {} from {} to {}",
                enrollment.getId(), from, target.displayName());

        return toResponse(saved);
    }

    /**
     * Closes out an enrolment.
     *
     * <p>Never a delete. Attendance, invoices and results reference this row,
     * and a school that removed it would lose the history behind a leaver's
     * character certificate.
     */
    @Transactional
    public EnrollmentResponse changeStatus(UUID enrollmentId,
                                           UpdateEnrollmentStatusRequest request) {
        Enrollment enrollment = find(enrollmentId);

        if (enrollment.getStatus() == request.status()) {
            return toResponse(enrollment);
        }
        if (request.status() == EnrollmentStatus.ENROLLED) {
            long occupied = enrollmentRepository.countOccupiedSeats(
                    enrollment.getSection().getId(), enrollment.getSession().getId());
            if (!enrollment.getSection().canAccept(occupied)) {
                throw new BusinessRuleException(
                        "%s is full, so this enrolment cannot be reinstated"
                                .formatted(enrollment.getSection().displayName()));
            }
        }

        enrollment.setStatus(request.status());
        return toResponse(enrollmentRepository.save(enrollment));
    }

    /** The register for a section: who to mark present in Phase 9. */
    @Transactional(readOnly = true)
    public List<EnrollmentResponse> roster(UUID sectionId) {
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();

        return enrollmentRepository
                .findEnrolledInSection(section.getId(), session.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    /** Every year a student has been placed in, newest first. */
    @Transactional(readOnly = true)
    public List<EnrollmentResponse> historyFor(UUID studentId) {
        Student student = findStudent(studentId);
        return enrollmentRepository.findByStudentIdOrderByEnrolledOnDesc(student.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    /** Where a student sits this year, if anywhere. */
    @Transactional(readOnly = true)
    public EnrollmentResponse currentFor(UUID studentId) {
        Student student = findStudent(studentId);
        AcademicSession session = academics.requireCurrentSession();

        return enrollmentRepository.findByStudentIdAndSessionId(student.getId(), session.getId())
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "%s is not enrolled for %s".formatted(student.fullName(), session.getName())));
    }

    // =====================================================================
    // Internals
    // =====================================================================

    /**
     * Saves and turns a losing race into a readable message.
     *
     * <p>The pre-checks above catch the ordinary case. This catches the one
     * where two clerks enrol the same child, or claim the same roll number,
     * at the same moment: the second INSERT hits a unique index and would
     * otherwise surface as a 500.
     */
    private Enrollment save(Enrollment enrollment) {
        try {
            return enrollmentRepository.saveAndFlush(enrollment);
        } catch (DataIntegrityViolationException exception) {
            String detail = String.valueOf(exception.getMostSpecificCause().getMessage());

            if (detail.contains("uq_enrollments_roll_number")) {
                throw DuplicateResourceException.of(
                        "Roll number", "value", enrollment.getRollNumber());
            }
            if (detail.contains("uq_enrollments_student_session")) {
                throw new BusinessRuleException(
                        "That student is already enrolled for this session");
            }
            throw exception;
        }
    }

    private void assignRollNumber(Enrollment enrollment, Section section,
                                 AcademicSession session, String requested) {
        if (requested == null || requested.isBlank()) {
            return;
        }
        String rollNumber = requested.trim();

        boolean taken = enrollmentRepository
                .findEnrolledInSection(section.getId(), session.getId()).stream()
                .filter(other -> !other.getId().equals(enrollment.getId()))
                .anyMatch(other -> rollNumber.equalsIgnoreCase(other.getRollNumber()));

        if (taken) {
            throw DuplicateResourceException.of("Roll number", "value", rollNumber);
        }
        enrollment.setRollNumber(rollNumber);
    }

    private Enrollment find(UUID id) {
        return enrollmentRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Enrolment", id));
    }

    private Student findStudent(UUID id) {
        return studentRepository.findByUuid(id)
                .filter(student -> !student.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
    }

    private EnrollmentResponse toResponse(Enrollment enrollment) {
        return new EnrollmentResponse(
                enrollment.getUuid(),
                enrollment.getStudent().getUuid(),
                enrollment.getStudent().getAdmissionNumber(),
                enrollment.getStudent().fullName(),
                enrollment.getSchoolClass().getUuid(),
                enrollment.getSchoolClass().getName(),
                enrollment.getSection().getUuid(),
                enrollment.getSection().displayName(),
                enrollment.getSession().getName(),
                enrollment.getRollNumber(),
                enrollment.getEnrolledOn(),
                enrollment.getStatus());
    }
}

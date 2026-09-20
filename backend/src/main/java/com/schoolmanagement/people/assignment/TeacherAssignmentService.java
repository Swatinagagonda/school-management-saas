package com.schoolmanagement.people.assignment;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.subject.ClassSubjectRepository;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentResponse;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Who teaches which subject in which section.
 *
 * <p><strong>This service writes authorisation data.</strong> Phase 9 will ask
 * {@code teachesSection(...)} before letting a teacher mark a register, and
 * Phase 11 before letting them enter marks. A careless row here is one teacher
 * editing another class's records, which is why every rule below is checked
 * even though some of them look like mere data hygiene.
 */
@Service
public class TeacherAssignmentService {

    private static final Logger log = LoggerFactory.getLogger(TeacherAssignmentService.class);

    private final TeacherAssignmentRepository assignmentRepository;
    private final ClassSubjectRepository classSubjectRepository;
    private final StaffRepository staffRepository;
    private final AcademicStructureService academics;

    public TeacherAssignmentService(TeacherAssignmentRepository assignmentRepository,
                                    ClassSubjectRepository classSubjectRepository,
                                    StaffRepository staffRepository,
                                    AcademicStructureService academics) {
        this.assignmentRepository = assignmentRepository;
        this.classSubjectRepository = classSubjectRepository;
        this.staffRepository = staffRepository;
        this.academics = academics;
    }

    @Transactional
    public TeacherAssignmentResponse assign(TeacherAssignmentRequest request) {
        AcademicSession session = academics.requireCurrentSession();
        Section section = academics.findSection(request.sectionId());
        Subject subject = academics.findSubject(request.subjectId());
        Staff teacher = findTeacher(request.staffId());

        // Non-teaching or departed staff must never gain access to a register.
        if (!teacher.canTeach()) {
            throw new BusinessRuleException(
                    "%s is not active teaching staff and cannot be assigned a subject."
                            .formatted(teacher.fullName()));
        }

        // The subject must actually be in that class's curriculum. Without
        // this, a school could grant access to a register for a subject the
        // class does not study -- a permission with no legitimate use.
        classSubjectRepository
                .findBySchoolClassIdAndSubjectIdAndSessionId(
                        section.getSchoolClass().getId(), subject.getId(), session.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "%s is not part of %s's curriculum. Add it to the class first."
                                .formatted(subject.getName(), section.getSchoolClass().getName())));

        // One teacher per subject per section: uq_teacher_assignment_subject_slot
        // backs this, so a race ends in a constraint violation rather than two
        // teachers owning the same marks.
        assignmentRepository
                .findBySectionIdAndSubjectIdAndSessionId(
                        section.getId(), subject.getId(), session.getId())
                .ifPresent(existing -> {
                    throw new BusinessRuleException(
                            "%s already teaches %s in %s. Remove that assignment first."
                                    .formatted(existing.getStaff().fullName(),
                                            subject.getName(), section.displayName()));
                });

        TeacherAssignment saved = assignmentRepository.save(
                new TeacherAssignment(teacher, section, subject, session));

        log.info("Assigned staff {} to subject {} in section {} for session {}",
                teacher.getId(), subject.getId(), section.getId(), session.getId());

        return toResponse(saved);
    }

    @Transactional
    public void unassign(UUID assignmentId) {
        TeacherAssignment assignment = assignmentRepository.findByUuid(assignmentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Assignment", assignmentId));

        assignmentRepository.delete(assignment);
        log.info("Removed teacher assignment {}", assignment.getId());
    }

    /** Everything taught in one section this session. */
    @Transactional(readOnly = true)
    public List<TeacherAssignmentResponse> forSection(UUID sectionId) {
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();

        return assignmentRepository.findBySectionIdAndSessionId(section.getId(), session.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /** One teacher's workload this session: the basis of their own dashboard. */
    @Transactional(readOnly = true)
    public List<TeacherAssignmentResponse> forTeacher(UUID staffId) {
        Staff teacher = findTeacher(staffId);
        AcademicSession session = academics.requireCurrentSession();

        return assignmentRepository.findByStaffIdAndSessionId(teacher.getId(), session.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Whether a teacher may act on a section this session.
     *
     * <p>Kept here rather than inline in Phase 9 so there is one definition of
     * the rule. Being a class teacher counts as well as teaching a subject:
     * the class teacher owns the daily register even for periods they do not
     * take themselves.
     */
    @Transactional(readOnly = true)
    public boolean mayAccessSection(Long staffId, Long sectionId) {
        AcademicSession session = academics.requireCurrentSession();
        return assignmentRepository.teachesSection(staffId, sectionId, session.getId());
    }

    private Staff findTeacher(UUID id) {
        return staffRepository.findByUuid(id)
                .filter(staff -> !staff.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", id));
    }

    private TeacherAssignmentResponse toResponse(TeacherAssignment assignment) {
        return new TeacherAssignmentResponse(
                assignment.getUuid(),
                assignment.getStaff().getUuid(),
                assignment.getStaff().fullName(),
                assignment.getStaff().getEmployeeNumber(),
                assignment.getSection().getUuid(),
                assignment.getSection().displayName(),
                assignment.getSubject().getUuid(),
                assignment.getSubject().getName(),
                assignment.getSubject().getCode(),
                assignment.getSession().getName());
    }
}

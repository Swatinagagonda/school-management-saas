package com.schoolmanagement.academics;

import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.ClassSubjectResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.schoolclass.SchoolClassRepository;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.academics.subject.ClassSubject;
import com.schoolmanagement.academics.subject.ClassSubjectRepository;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.academics.subject.SubjectRepository;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.assignment.TeacherAssignment;
import com.schoolmanagement.people.assignment.TeacherAssignmentRepository;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Classes, sections and subjects for the caller's school.
 *
 * <p>The structure everything downstream depends on: attendance is taken per
 * section, fees are structured per class, exams are scheduled per class and
 * subject. That dependency is why deletion here is guarded so carefully --
 * removing a class with enrolments would strand attendance and fee history.
 */
@Service
public class AcademicStructureService {

    private static final Logger log = LoggerFactory.getLogger(AcademicStructureService.class);

    private final SchoolClassRepository classRepository;
    private final SectionRepository sectionRepository;
    private final SubjectRepository subjectRepository;
    private final ClassSubjectRepository classSubjectRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final TeacherAssignmentRepository assignmentRepository;
    private final StaffRepository staffRepository;
    private final CampusRepository campusRepository;
    private final AcademicSessionRepository sessionRepository;

    public AcademicStructureService(SchoolClassRepository classRepository,
                                    SectionRepository sectionRepository,
                                    SubjectRepository subjectRepository,
                                    ClassSubjectRepository classSubjectRepository,
                                    EnrollmentRepository enrollmentRepository,
                                    TeacherAssignmentRepository assignmentRepository,
                                    StaffRepository staffRepository,
                                    CampusRepository campusRepository,
                                    AcademicSessionRepository sessionRepository) {
        this.classRepository = classRepository;
        this.sectionRepository = sectionRepository;
        this.subjectRepository = subjectRepository;
        this.classSubjectRepository = classSubjectRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.staffRepository = staffRepository;
        this.campusRepository = campusRepository;
        this.sessionRepository = sessionRepository;
    }

    // =====================================================================
    // Classes
    // =====================================================================

    /**
     * Every class with its sections and live occupancy.
     *
     * <p>Built from three queries regardless of how many classes there are:
     * classes, then all sections, then seat counts. Asking per class would be
     * an N+1 on the main academics screen.
     */
    @Transactional(readOnly = true)
    public List<ClassResponse> listClasses() {
        List<SchoolClass> classes = classRepository.findAllByDeletedAtIsNullOrderByDisplayOrderAscNameAsc();
        if (classes.isEmpty()) {
            return List.of();
        }

        Optional<AcademicSession> current = sessionRepository.findByCurrentTrue();
        Map<Long, List<Section>> sectionsByClass = sectionRepository.findAllActive().stream()
                .collect(Collectors.groupingBy(section -> section.getSchoolClass().getId()));

        return classes.stream().map(schoolClass -> {
            List<Section> sections = sectionsByClass.getOrDefault(schoolClass.getId(), List.of());
            List<SectionResponse> sectionResponses = sections.stream()
                    .map(section -> toSectionResponse(section, current.orElse(null)))
                    .toList();

            long total = sectionResponses.stream().mapToLong(SectionResponse::occupied).sum();

            return new ClassResponse(
                    schoolClass.getUuid(), schoolClass.getName(), schoolClass.getNumericLevel(),
                    schoolClass.getDisplayOrder(),
                    schoolClass.getCampus() == null ? null : schoolClass.getCampus().getUuid(),
                    schoolClass.getCampus() == null ? null : schoolClass.getCampus().getName(),
                    sectionResponses, total);
        }).toList();
    }

    @Transactional
    public ClassResponse createClass(ClassRequest request) {
        classRepository.findByNameAndDeletedAtIsNull(request.name())
                .ifPresent(existing -> {
                    throw DuplicateResourceException.of("Class", "name", request.name());
                });

        SchoolClass schoolClass = new SchoolClass(request.name(), request.numericLevel());
        if (request.campusId() != null) {
            schoolClass.setCampus(campusRepository.findByUuid(request.campusId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Campus", request.campusId())));
        }

        SchoolClass saved = classRepository.save(schoolClass);
        log.info("Created class {} ({})", saved.getId(), saved.getName());
        return toClassResponse(saved, List.of());
    }

    @Transactional
    public ClassResponse updateClass(UUID id, ClassRequest request) {
        SchoolClass schoolClass = findClass(id);

        classRepository.findByNameAndDeletedAtIsNull(request.name())
                .filter(other -> !other.getId().equals(schoolClass.getId()))
                .ifPresent(other -> {
                    throw DuplicateResourceException.of("Class", "name", request.name());
                });

        schoolClass.setName(request.name());
        schoolClass.setNumericLevel(request.numericLevel());
        schoolClass.setDisplayOrder(request.numericLevel());

        SchoolClass saved = classRepository.save(schoolClass);
        return toClassResponse(saved, sectionsOf(saved));
    }

    /**
     * Archives a class.
     *
     * <p>Refused outright if any student has ever been enrolled in it.
     * Attendance, invoices and results all point at the enrolment, so removing
     * the class would leave that history referring to nothing.
     */
    @Transactional
    public void deleteClass(UUID id) {
        SchoolClass schoolClass = findClass(id);

        if (enrollmentRepository.existsBySchoolClassId(schoolClass.getId())) {
            throw new BusinessRuleException(
                    "This class has enrolled students and cannot be deleted. "
                            + "Move them to another class first.");
        }

        sectionsOf(schoolClass).forEach(section -> {
            section.markDeleted();
            sectionRepository.save(section);
        });

        schoolClass.markDeleted();
        classRepository.save(schoolClass);
        log.info("Archived class {}", schoolClass.getId());
    }

    // =====================================================================
    // Sections
    // =====================================================================

    @Transactional
    public SectionResponse createSection(UUID classId, SectionRequest request) {
        SchoolClass schoolClass = findClass(classId);

        sectionRepository.findByClassAndName(schoolClass.getId(), request.name())
                .ifPresent(existing -> {
                    throw DuplicateResourceException.of("Section", "name", request.name());
                });

        Section section = new Section(schoolClass, request.name(), request.capacity());
        section.setClassTeacher(resolveTeacher(request.classTeacherId()));

        Section saved = sectionRepository.save(section);
        return toSectionResponse(saved, sessionRepository.findByCurrentTrue().orElse(null));
    }

    @Transactional
    public SectionResponse updateSection(UUID sectionId, SectionRequest request) {
        Section section = findSection(sectionId);

        sectionRepository.findByClassAndName(section.getSchoolClass().getId(), request.name())
                .filter(other -> !other.getId().equals(section.getId()))
                .ifPresent(other -> {
                    throw DuplicateResourceException.of("Section", "name", request.name());
                });

        AcademicSession current = sessionRepository.findByCurrentTrue().orElse(null);

        // Capacity cannot be cut below the students already sitting in it.
        // Allowing it would leave the section permanently over capacity with
        // no way for the school to act on the warning.
        if (request.capacity() != null && current != null) {
            long occupied = enrollmentRepository.countOccupiedSeats(section.getId(), current.getId());
            if (request.capacity() < occupied) {
                throw new BusinessRuleException(
                        "This section already has %d students, so capacity cannot be set to %d."
                                .formatted(occupied, request.capacity()));
            }
        }

        section.setName(request.name());
        section.setCapacity(request.capacity());
        section.setClassTeacher(resolveTeacher(request.classTeacherId()));

        return toSectionResponse(sectionRepository.save(section), current);
    }

    @Transactional
    public void deleteSection(UUID sectionId) {
        Section section = findSection(sectionId);

        if (enrollmentRepository.existsBySectionId(section.getId())) {
            throw new BusinessRuleException(
                    "This section has enrolled students and cannot be deleted. "
                            + "Move them to another section first.");
        }

        section.markDeleted();
        sectionRepository.save(section);
    }

    @Transactional(readOnly = true)
    public List<SectionResponse> listAllSections() {
        AcademicSession current = sessionRepository.findByCurrentTrue().orElse(null);
        return sectionRepository.findAllActive().stream()
                .map(section -> toSectionResponse(section, current))
                .toList();
    }

    // =====================================================================
    // Subjects
    // =====================================================================

    @Transactional(readOnly = true)
    public List<SubjectResponse> listSubjects() {
        AcademicSession current = sessionRepository.findByCurrentTrue().orElse(null);
        return subjectRepository.findAllByDeletedAtIsNullOrderByNameAsc().stream()
                .map(subject -> new SubjectResponse(
                        subject.getUuid(), subject.getName(), subject.getCode(),
                        subject.getSubjectType(), classCount(subject, current)))
                .toList();
    }

    /**
     * Classes studying the subject in the current school year only (owner, 2026-11-02): counting every year
     * showed "studied by 11 classes" in a 10-class school whose next year already had one class set up.
     */
    private long classCount(Subject subject, AcademicSession current) {
        return current == null ? 0 : classSubjectRepository.countBySubjectIdAndSessionId(subject.getId(), current.getId());
    }

    @Transactional
    public SubjectResponse createSubject(SubjectRequest request) {
        String code = request.code().toUpperCase(Locale.ROOT);

        subjectRepository.findByCodeAndDeletedAtIsNull(code)
                .ifPresent(existing -> {
                    throw DuplicateResourceException.of("Subject", "code", code);
                });

        Subject saved = subjectRepository.save(
                new Subject(request.name(), code, request.subjectType()));

        return new SubjectResponse(saved.getUuid(), saved.getName(), saved.getCode(),
                saved.getSubjectType(), 0);
    }

    @Transactional
    public SubjectResponse updateSubject(UUID id, SubjectRequest request) {
        Subject subject = findSubject(id);
        String code = request.code().toUpperCase(Locale.ROOT);

        subjectRepository.findByCodeAndDeletedAtIsNull(code)
                .filter(other -> !other.getId().equals(subject.getId()))
                .ifPresent(other -> {
                    throw DuplicateResourceException.of("Subject", "code", code);
                });

        subject.setName(request.name());
        subject.setCode(code);
        subject.setSubjectType(request.subjectType());

        Subject saved = subjectRepository.save(subject);
        return new SubjectResponse(saved.getUuid(), saved.getName(), saved.getCode(),
                saved.getSubjectType(), classCount(saved, sessionRepository.findByCurrentTrue().orElse(null)));
    }

    @Transactional
    public void deleteSubject(UUID id) {
        Subject subject = findSubject(id);

        if (classSubjectRepository.countBySubjectId(subject.getId()) > 0) {
            throw new BusinessRuleException(
                    "This subject is used by a class and cannot be deleted. "
                            + "Remove it from those classes first.");
        }
        if (assignmentRepository.countBySubjectId(subject.getId()) > 0) {
            throw new BusinessRuleException(
                    "This subject is assigned to a teacher and cannot be deleted.");
        }

        subject.markDeleted();
        subjectRepository.save(subject);
    }

    // =====================================================================
    // Curriculum: which subjects a class studies
    // =====================================================================

    @Transactional(readOnly = true)
    public List<ClassSubjectResponse> listCurriculum(UUID classId) {
        SchoolClass schoolClass = findClass(classId);
        AcademicSession session = requireCurrentSession();

        List<Section> sections = sectionsOf(schoolClass);

        // Teacher per subject, across every section of this class. Loaded once
        // rather than per subject.
        Map<Long, TeacherAssignment> teacherBySubject = sections.stream()
                .flatMap(section ->
                        assignmentRepository.findBySectionIdAndSessionId(
                                section.getId(), session.getId()).stream())
                .collect(Collectors.toMap(
                        assignment -> assignment.getSubject().getId(),
                        Function.identity(),
                        (first, second) -> first));

        return classSubjectRepository
                .findByClassAndSession(schoolClass.getId(), session.getId()).stream()
                .map(entry -> {
                    TeacherAssignment assignment = teacherBySubject.get(entry.getSubject().getId());
                    return new ClassSubjectResponse(
                            entry.getSubject().getUuid(),
                            entry.getSubject().getName(),
                            entry.getSubject().getCode(),
                            entry.getMaxMarks(), entry.getPassingMarks(), entry.isElective(),
                            assignment == null ? null : assignment.getStaff().getUuid(),
                            assignment == null ? null : assignment.getStaff().fullName());
                })
                .toList();
    }

    @Transactional
    public ClassSubjectResponse addSubjectToClass(UUID classId, ClassSubjectRequest request) {
        SchoolClass schoolClass = findClass(classId);
        Subject subject = findSubject(request.subjectId());
        AcademicSession session = requireCurrentSession();

        if (request.passingMarks() > request.maxMarks()) {
            throw new BusinessRuleException("Passing marks cannot exceed maximum marks");
        }

        classSubjectRepository
                .findBySchoolClassIdAndSubjectIdAndSessionId(
                        schoolClass.getId(), subject.getId(), session.getId())
                .ifPresent(existing -> {
                    throw new BusinessRuleException(
                            "%s is already one of this class's subjects".formatted(subject.getName()));
                });

        ClassSubject entry = new ClassSubject(schoolClass, subject, session);
        entry.setMaxMarks(request.maxMarks());
        entry.setPassingMarks(request.passingMarks());
        entry.setElective(request.elective());

        ClassSubject saved = classSubjectRepository.save(entry);
        return new ClassSubjectResponse(subject.getUuid(), subject.getName(), subject.getCode(),
                saved.getMaxMarks(), saved.getPassingMarks(), saved.isElective(), null, null);
    }

    @Transactional
    public void removeSubjectFromClass(UUID classId, UUID subjectId) {
        SchoolClass schoolClass = findClass(classId);
        Subject subject = findSubject(subjectId);
        AcademicSession session = requireCurrentSession();

        ClassSubject entry = classSubjectRepository
                .findBySchoolClassIdAndSubjectIdAndSessionId(
                        schoolClass.getId(), subject.getId(), session.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "That subject is not one of this class's subjects"));

        classSubjectRepository.delete(entry);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    public SchoolClass findClass(UUID id) {
        return classRepository.findByUuid(id)
                .filter(schoolClass -> !schoolClass.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Class", id));
    }

    public Section findSection(UUID id) {
        return sectionRepository.findByUuid(id)
                .filter(section -> !section.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Section", id));
    }

    public Subject findSubject(UUID id) {
        return subjectRepository.findByUuid(id)
                .filter(subject -> !subject.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Subject", id));
    }

    /**
     * Refuses unless a subject is part of a class's curriculum this session.
     *
     * <p>Shared by teacher assignment and exam scheduling, because both mean
     * the same thing by it: you cannot assign, or examine, a subject the class
     * does not study.
     */
    public void requireSubjectInCurriculum(SchoolClass schoolClass, Subject subject) {
        AcademicSession session = requireCurrentSession();

        classSubjectRepository
                .findBySchoolClassIdAndSubjectIdAndSessionId(
                        schoolClass.getId(), subject.getId(), session.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "%s is not one of %s's subjects. Add it to the class first."
                                .formatted(subject.getName(), schoolClass.getName())));
    }

    public AcademicSession requireCurrentSession() {
        return sessionRepository.findByCurrentTrue()
                .orElseThrow(() -> new BusinessRuleException(
                        "No academic session is set. Create one before setting up classes."));
    }

    /**
     * Only active teaching staff may be a class teacher.
     *
     * <p>Without this an administrator could make the accountant responsible
     * for a register, and Phase 9 would then let them mark it.
     */
    private Staff resolveTeacher(UUID teacherId) {
        if (teacherId == null) {
            return null;
        }
        Staff teacher = staffRepository.findByUuid(teacherId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", teacherId));

        if (!teacher.canTeach()) {
            throw new BusinessRuleException(
                    "%s is not active teaching staff and cannot be a class teacher."
                            .formatted(teacher.fullName()));
        }
        return teacher;
    }

    private List<Section> sectionsOf(SchoolClass schoolClass) {
        return new ArrayList<>(sectionRepository.findByClassId(schoolClass.getId()));
    }

    private ClassResponse toClassResponse(SchoolClass schoolClass, List<Section> sections) {
        AcademicSession current = sessionRepository.findByCurrentTrue().orElse(null);
        List<SectionResponse> sectionResponses = sections.stream()
                .map(section -> toSectionResponse(section, current))
                .toList();

        return new ClassResponse(
                schoolClass.getUuid(), schoolClass.getName(), schoolClass.getNumericLevel(),
                schoolClass.getDisplayOrder(),
                schoolClass.getCampus() == null ? null : schoolClass.getCampus().getUuid(),
                schoolClass.getCampus() == null ? null : schoolClass.getCampus().getName(),
                sectionResponses,
                sectionResponses.stream().mapToLong(SectionResponse::occupied).sum());
    }

    private SectionResponse toSectionResponse(Section section, AcademicSession session) {
        long occupied = session == null
                ? 0
                : enrollmentRepository.countOccupiedSeats(section.getId(), session.getId());

        return new SectionResponse(
                section.getUuid(), section.getName(), section.displayName(),
                section.getSchoolClass().getUuid(), section.getSchoolClass().getName(),
                section.getCapacity(), occupied,
                section.getClassTeacher() == null ? null : section.getClassTeacher().getUuid(),
                section.getClassTeacher() == null ? null : section.getClassTeacher().fullName());
    }
}

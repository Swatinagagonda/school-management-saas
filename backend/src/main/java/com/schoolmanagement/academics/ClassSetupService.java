package com.schoolmanagement.academics;

import com.schoolmanagement.academics.dto.ClassSetupStatus;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.schoolclass.SchoolClassRepository;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.academics.subject.ClassSubject;
import com.schoolmanagement.academics.subject.ClassSubjectRepository;
import com.schoolmanagement.people.assignment.TeacherAssignmentRepository;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentSpecifications;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The class set-up guide's counts (owner, 2026-11-02): classes, sections and class teachers, each class's
 * subjects and their teachers, and students placed in a class, for the current school year. Read only.
 */
@Service
public class ClassSetupService {

    private final SchoolClassRepository classRepository;
    private final SectionRepository sectionRepository;
    private final ClassSubjectRepository classSubjectRepository;
    private final TeacherAssignmentRepository assignmentRepository;
    private final StudentRepository studentRepository;
    private final AcademicSessionRepository sessionRepository;

    public ClassSetupService(SchoolClassRepository classRepository, SectionRepository sectionRepository,
                             ClassSubjectRepository classSubjectRepository,
                             TeacherAssignmentRepository assignmentRepository, StudentRepository studentRepository,
                             AcademicSessionRepository sessionRepository) {
        this.classRepository = classRepository;
        this.sectionRepository = sectionRepository;
        this.classSubjectRepository = classSubjectRepository;
        this.assignmentRepository = assignmentRepository;
        this.studentRepository = studentRepository;
        this.sessionRepository = sessionRepository;
    }

    @Transactional(readOnly = true)
    public ClassSetupStatus status() {
        List<SchoolClass> classes = classRepository.findAllByDeletedAtIsNullOrderByDisplayOrderAscNameAsc();
        Map<Long, List<Section>> sectionsByClass = sectionRepository.findAllActive().stream()
                .collect(Collectors.groupingBy(section -> section.getSchoolClass().getId()));
        AcademicSession current = sessionRepository.findByCurrentTrue().orElse(null);

        int withoutSections = 0;
        int withoutTeacher = 0;
        UUID firstMissingSections = null;
        int withoutSubjects = 0;
        int untaught = 0;
        UUID firstMissingTeachers = null;
        UUID firstSection = null;

        for (SchoolClass schoolClass : classes) {
            List<Section> sections = sectionsByClass.getOrDefault(schoolClass.getId(), List.of());
            long noTeacher = sections.stream().filter(section -> section.getClassTeacher() == null).count();
            if (sections.isEmpty()) {
                withoutSections++;
            }
            withoutTeacher += (int) noTeacher;
            if (firstMissingSections == null && (sections.isEmpty() || noTeacher > 0)) {
                firstMissingSections = schoolClass.getUuid();
            }
            if (firstSection == null && !sections.isEmpty()) {
                firstSection = sections.getFirst().getUuid();
            }
            if (current == null) {
                continue;
            }

            // Every subject the class studies needs a teacher in each of its sections.
            List<ClassSubject> subjects = classSubjectRepository.findByClassAndSession(schoolClass.getId(), current.getId());
            boolean missingTeacher = false;
            if (subjects.isEmpty()) {
                withoutSubjects++;
                missingTeacher = true;
            } else {
                for (Section section : sections) {
                    Set<Long> taught = assignmentRepository.findBySectionIdAndSessionId(section.getId(), current.getId())
                            .stream().map(assignment -> assignment.getSubject().getId()).collect(Collectors.toSet());
                    if (subjects.stream().anyMatch(subject -> !taught.contains(subject.getSubject().getId()))) {
                        missingTeacher = true;
                    }
                }
                if (missingTeacher) {
                    untaught++;
                }
            }
            if (missingTeacher && firstMissingTeachers == null) {
                firstMissingTeachers = schoolClass.getUuid();
            }
        }

        long notPlaced = studentRepository.count(StudentSpecifications.filter(null, StudentStatus.ACTIVE, null, null)
                .and(StudentSpecifications.notPlaced()));

        return new ClassSetupStatus(classes.size(), withoutSections, withoutTeacher, firstMissingSections,
                withoutSubjects, untaught, firstMissingTeachers, notPlaced, firstSection);
    }
}

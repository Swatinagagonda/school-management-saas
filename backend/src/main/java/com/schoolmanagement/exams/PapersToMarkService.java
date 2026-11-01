package com.schoolmanagement.exams;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.exams.dto.PaperToMark;
import com.schoolmanagement.people.assignment.TeacherAssignment;
import com.schoolmanagement.people.assignment.TeacherAssignmentRepository;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The signed-in teacher's own papers still taking marks, each with how many of the section's students have a
 * mark (owner, 2026-11-01: "Papers to mark" on the marks page and "Marks to enter" on the dashboard).
 *
 * <p>Read only, and no wider than {@link MarksAuthorizer}: it lists exactly the (section, subject) pairs the
 * caller is assigned this session, so every paper here is one they may already open. A login with no staff
 * record, or no assignments (an administrator, a principal), gets an empty list; they keep the full pickers.
 */
@Service
public class PapersToMarkService {

    private final CurrentUser currentUser;
    private final StaffRepository staffRepository;
    private final TeacherAssignmentRepository assignmentRepository;
    private final AcademicStructureService academics;
    private final ExamRepository examRepository;
    private final ExamScheduleRepository scheduleRepository;
    private final ExamResultRepository resultRepository;
    private final EnrollmentRepository enrollmentRepository;

    public PapersToMarkService(CurrentUser currentUser, StaffRepository staffRepository,
                               TeacherAssignmentRepository assignmentRepository,
                               AcademicStructureService academics, ExamRepository examRepository,
                               ExamScheduleRepository scheduleRepository, ExamResultRepository resultRepository,
                               EnrollmentRepository enrollmentRepository) {
        this.currentUser = currentUser;
        this.staffRepository = staffRepository;
        this.assignmentRepository = assignmentRepository;
        this.academics = academics;
        this.examRepository = examRepository;
        this.scheduleRepository = scheduleRepository;
        this.resultRepository = resultRepository;
        this.enrollmentRepository = enrollmentRepository;
    }

    @Transactional(readOnly = true)
    public List<PaperToMark> mine() {
        Optional<Staff> staff = currentUser.principal()
                .map(UserPrincipal::getId)
                .flatMap(staffRepository::findByUserId);
        if (staff.isEmpty()) {
            return List.of();
        }
        AcademicSession session = academics.requireCurrentSession();
        List<TeacherAssignment> assignments =
                assignmentRepository.findByStaffIdAndSessionId(staff.get().getId(), session.getId());
        if (assignments.isEmpty()) {
            return List.of();
        }

        List<PaperToMark> papers = new ArrayList<>();
        for (Exam exam : examRepository.findForSession(session.getId())) {
            if (!exam.acceptsMarks()) {
                continue;
            }
            for (ExamSchedule paper : scheduleRepository.findForExam(exam.getId())) {
                for (TeacherAssignment assignment : assignments) {
                    boolean theirs = assignment.getSubject().getId().equals(paper.getSubject().getId())
                            && assignment.getSection().getSchoolClass().getId().equals(paper.getSchoolClass().getId());
                    if (theirs) {
                        papers.add(toPaper(exam, paper, assignment, session));
                    }
                }
            }
        }
        papers.sort(Comparator.comparing(PaperToMark::examDate)
                .thenComparing(PaperToMark::className)
                .thenComparing(PaperToMark::sectionName)
                .thenComparing(PaperToMark::subjectName));
        return papers;
    }

    private PaperToMark toPaper(Exam exam, ExamSchedule paper, TeacherAssignment assignment, AcademicSession session) {
        Set<Long> enrolled = enrollmentRepository
                .findEnrolledInSection(assignment.getSection().getId(), session.getId()).stream()
                .map(Enrollment::getStudent)
                .map(student -> student.getId())
                .collect(Collectors.toSet());
        // A student counts once marked or marked absent, as on the marks page.
        int entered = (int) resultRepository.findForSchedule(paper.getId()).stream()
                .filter(result -> enrolled.contains(result.getStudent().getId()))
                .filter(result -> result.isAbsent() || result.getMarksObtained() != null)
                .count();
        return new PaperToMark(
                exam.getUuid(), exam.getName(), paper.getUuid(), paper.getSubject().getName(),
                paper.getSchoolClass().getName(), assignment.getSection().getUuid(), assignment.getSection().getName(),
                paper.getExamDate(), entered, enrolled.size());
    }
}

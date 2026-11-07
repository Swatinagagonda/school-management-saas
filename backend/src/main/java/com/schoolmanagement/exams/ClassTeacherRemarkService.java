package com.schoolmanagement.exams;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.dto.RemarkDtos.RemarkRow;
import com.schoolmanagement.exams.dto.RemarkDtos.RemarksSheet;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The class teacher's remark (owner, 2026-11-07): one per student per exam,
 * printed on the marksheet. Written by the section's class teacher, or by
 * whoever manages exams; everyone who can read results can read it.
 */
@Service
public class ClassTeacherRemarkService {

    private static final String EXAM_MANAGER = "exam:manage";

    private final ExamService exams;
    private final ExamStudentRemarkRepository remarks;
    private final EnrollmentRepository enrollments;
    private final StudentRepository students;
    private final AcademicStructureService academics;
    private final CurrentUser currentUser;
    private final UserRepository users;

    public ClassTeacherRemarkService(ExamService exams, ExamStudentRemarkRepository remarks,
                                     EnrollmentRepository enrollments, StudentRepository students,
                                     AcademicStructureService academics, CurrentUser currentUser,
                                     UserRepository users) {
        this.exams = exams;
        this.remarks = remarks;
        this.enrollments = enrollments;
        this.students = students;
        this.academics = academics;
        this.currentUser = currentUser;
        this.users = users;
    }

    /** Every student of the section in that exam's year, in roll order, with their remark. */
    @Transactional(readOnly = true)
    public RemarksSheet forSection(UUID examId, UUID sectionId) {
        Exam exam = exams.find(examId);
        Section section = academics.findSection(sectionId);
        Map<Long, ExamStudentRemark> byStudent = new HashMap<>();
        for (ExamStudentRemark remark : remarks.findByExamId(exam.getId())) {
            byStudent.put(remark.getStudentId(), remark);
        }
        List<RemarkRow> rows = enrollments.findEnrolledInSection(section.getId(), exam.getSession().getId()).stream()
                .map(e -> row(e, byStudent.get(e.getStudent().getId())))
                .toList();
        return new RemarksSheet(canEdit(section),
                section.getClassTeacher() == null ? null : section.getClassTeacher().fullName(), rows);
    }

    /** Saves the teacher's remark; an empty one removes it. */
    @Transactional
    public RemarkRow save(UUID examId, UUID studentId, String text) {
        Exam exam = exams.find(examId);
        Enrollment enrollment = enrollmentFor(exam, studentId);
        requireCanEdit(enrollment.getSection());
        String cleaned = text == null ? "" : text.strip();
        if (cleaned.length() > ExamStudentRemark.MAX_LENGTH) {
            throw new BusinessRuleException("A remark can be at most %d characters.".formatted(ExamStudentRemark.MAX_LENGTH));
        }
        Long studentDbId = enrollment.getStudent().getId();
        var existing = remarks.findByExamIdAndStudentId(exam.getId(), studentDbId);
        if (cleaned.isEmpty()) {
            existing.ifPresent(remarks::delete);
            return row(enrollment, null);
        }
        ExamStudentRemark remark = existing.orElseGet(() -> new ExamStudentRemark(exam.getId(), studentDbId));
        remark.write(cleaned, signedInName());
        return row(enrollment, remarks.save(remark));
    }

    /**
     * The student, when the caller may write their remark for this exam: for
     * the AI's suggestion, which is asked for only by someone who could save it.
     */
    @Transactional(readOnly = true)
    public Student requireCanWrite(UUID examId, UUID studentId) {
        Enrollment enrollment = enrollmentFor(exams.find(examId), studentId);
        requireCanEdit(enrollment.getSection());
        return enrollment.getStudent();
    }

    /** The remarks of one exam, by the student's public id, for the marksheets. */
    @Transactional(readOnly = true)
    public Map<UUID, String> byStudent(Exam exam) {
        Map<Long, String> byId = new HashMap<>();
        for (ExamStudentRemark remark : remarks.findByExamId(exam.getId())) {
            byId.put(remark.getStudentId(), remark.getRemark());
        }
        Map<UUID, String> out = new HashMap<>();
        if (byId.isEmpty()) {
            return out;
        }
        for (Student student : students.findAllById(byId.keySet())) {
            out.put(student.getUuid(), byId.get(student.getId()));
        }
        return out;
    }

    // =====================================================================

    private Enrollment enrollmentFor(Exam exam, UUID studentId) {
        AcademicSession session = exam.getSession();
        Student student = students.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        return enrollments.findByStudentIdAndSessionId(student.getId(), session.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "%s was not in a class in %s".formatted(student.fullName(), session.getName())));
    }

    private boolean canEdit(Section section) {
        if (currentUser.has(EXAM_MANAGER)) {
            return true;
        }
        Long me = currentUser.id();
        return me != null && section.getClassTeacher() != null && section.getClassTeacher().getUser() != null
                && me.equals(section.getClassTeacher().getUser().getId());
    }

    private void requireCanEdit(Section section) {
        if (!canEdit(section)) {
            throw new MarksAuthorizer.MarksAccessDeniedException(
                    "Only the class teacher of this section can write its remarks.");
        }
    }

    private static RemarkRow row(Enrollment e, ExamStudentRemark remark) {
        return new RemarkRow(e.getStudent().getUuid(), e.getStudent().fullName(), e.getRollNumber(),
                remark == null ? null : remark.getRemark(), remark == null ? null : remark.getWrittenBy());
    }

    private String signedInName() {
        Long id = currentUser.id();
        return id == null ? null : users.findById(id).map(user -> user.fullName()).orElse(null);
    }
}

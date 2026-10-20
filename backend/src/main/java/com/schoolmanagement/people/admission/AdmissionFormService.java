package com.schoolmanagement.people.admission;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.FeePrintService;
import com.schoolmanagement.people.admission.dto.AdmissionFormPrint;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The printed admission form: the school's header, the student as admitted,
 * where they sit this session, and their parents.
 *
 * <p>Built from the same {@link StudentService#get} the student page uses, so
 * the form and the screen cannot disagree, and another school's student is a
 * 404 here exactly as it is there.
 */
@Service
public class AdmissionFormService {

    private final StudentService students;
    private final StudentRepository studentRepository;
    private final EnrollmentRepository enrollments;
    private final SchoolRepository schools;
    private final SchoolClock clock;

    public AdmissionFormService(StudentService students,
                                StudentRepository studentRepository,
                                EnrollmentRepository enrollments,
                                SchoolRepository schools,
                                SchoolClock clock) {
        this.students = students;
        this.studentRepository = studentRepository;
        this.enrollments = enrollments;
        this.schools = schools;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdmissionFormPrint print(UUID studentId) {
        StudentDetail detail = students.get(studentId);
        Student student = studentRepository.findByUuid(studentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        Enrollment now = enrollments.findCurrentForStudents(List.of(student.getId())).stream().findFirst().orElse(null);

        Long schoolId = TenantContext.require();
        var letterhead = FeePrintService.letterhead(schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId)));

        return new AdmissionFormPrint(
                letterhead,
                detail,
                now == null ? null : now.getSchoolClass().getName(),
                now == null ? null : now.getSection().getName(),
                now == null ? null : now.getRollNumber(),
                now == null ? null : now.getSession().getName(),
                clock.today());
    }
}

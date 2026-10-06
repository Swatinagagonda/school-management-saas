package com.schoolmanagement.exams;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.exams.dto.MarkCorrectionDtos;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Correcting one mark on a published exam.
 *
 * <p>Publishing stays terminal: normal marks entry is still refused, and
 * nothing else about a published exam can change. This is the one narrow way
 * through, for a school admin ({@code marks:correct}):
 *
 * <ul>
 *   <li>complete a paper marked Absent, or one never entered, with a mark;</li>
 *   <li>change an entered mark to a different one.</li>
 * </ul>
 *
 * <p>Every correction needs a reason and is recorded -- who, when, from what,
 * to what -- in a log the application cannot rewrite. Results are derived on
 * read, so the total, grade, outcome and positions follow at once everywhere.
 * The family members who were told when the results were published are told
 * the result changed, after the change commits.
 *
 * <p>Nobody corrects their own child's mark: an admin linked to the student
 * as a parent or guardian is refused, as nobody acts on their own pay or loan.
 */
@Service
public class MarkCorrectionService {

    private static final Logger log = LoggerFactory.getLogger(MarkCorrectionService.class);

    private final ExamService exams;
    private final ExamResultRepository results;
    private final MarkCorrectionRepository corrections;
    private final ResultService resultService;
    private final StudentRepository students;
    private final EnrollmentRepository enrollments;
    private final StudentGuardianRepository guardianLinks;
    private final AcademicStructureService academics;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;

    public MarkCorrectionService(ExamService exams, ExamResultRepository results,
                                 MarkCorrectionRepository corrections, ResultService resultService,
                                 StudentRepository students, EnrollmentRepository enrollments,
                                 StudentGuardianRepository guardianLinks, AcademicStructureService academics,
                                 UserRepository users, CurrentUser currentUser, ApplicationEventPublisher events) {
        this.exams = exams;
        this.results = results;
        this.corrections = corrections;
        this.resultService = resultService;
        this.students = students;
        this.enrollments = enrollments;
        this.guardianLinks = guardianLinks;
        this.academics = academics;
        this.users = users;
        this.currentUser = currentUser;
        this.events = events;
    }

    @Transactional
    public MarkCorrectionDtos.Outcome correct(MarkCorrectionDtos.Request request) {
        String reason = request.reason() == null ? "" : request.reason().trim();
        if (reason.length() < 10 || reason.length() > 500) {
            throw new BusinessRuleException("Give the reason for the correction, in 10 to 500 characters");
        }
        if (request.marks() == null) {
            throw new BusinessRuleException("Enter the new mark");
        }
        if (request.marks().stripTrailingZeros().scale() > 2) {
            throw new BusinessRuleException("A mark has at most two decimal places");
        }
        // Stored as NUMERIC(6,2); kept the same in memory, so what is returned
        // and recorded reads "95.00" as it will from the database.
        BigDecimal newMarks = request.marks().setScale(2, java.math.RoundingMode.UNNECESSARY);
        ExamSchedule paper = exams.findSchedule(request.scheduleId());
        Exam exam = paper.getExam();
        if (!exam.isPublished()) {
            throw new BusinessRuleException(
                    "%s is not published yet: enter marks the usual way".formatted(exam.getName()));
        }

        Student student = students.findByUuid(request.studentId())
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", request.studentId()));
        AcademicSession session = academics.requireCurrentSession();
        Enrollment enrollment = enrollments.findByStudentIdAndSessionId(student.getId(), session.getId())
                .filter(e -> e.getSchoolClass().getId().equals(paper.getSchoolClass().getId()))
                .orElseThrow(() -> new BusinessRuleException(
                        "%s does not sit %s in %s".formatted(student.fullName(),
                                paper.getSubject().getName(), exam.getName())));

        Long me = currentUser.id();
        boolean ownChild = guardianLinks.findByStudentId(student.getId()).stream()
                .map(link -> link.getGuardian().getUser())
                .anyMatch(user -> user != null && Objects.equals(user.getId(), me));
        if (ownChild) {
            throw new BusinessRuleException(
                    "This is your own child's result; someone else must correct it.");
        }

        if (!paper.accepts(newMarks)) {
            throw new BusinessRuleException("%s is outside 0-%s for this paper".formatted(
                    newMarks.stripTrailingZeros().toPlainString(), paper.getMaxMarks().stripTrailingZeros().toPlainString()));
        }

        ExamResult result = results.findForSchedule(paper.getId()).stream()
                .filter(r -> r.getStudent().getId().equals(student.getId()))
                .findFirst()
                .orElseGet(() -> new ExamResult(paper, student));
        BigDecimal oldMarks = result.getMarksObtained();
        boolean oldAbsent = result.isAbsent();
        if (!oldAbsent && oldMarks != null && oldMarks.compareTo(newMarks) == 0) {
            throw new BusinessRuleException("That is already the mark: there is nothing to correct");
        }

        Instant now = Instant.now();
        // The remark stays: a correction changes the mark, not what the teacher wrote.
        result.award(newMarks, result.getRemarks(), me);
        results.save(result);
        MarkCorrection correction = corrections.save(new MarkCorrection(
                result, oldMarks, oldAbsent, newMarks, reason, me, now));

        log.info("Mark corrected on published exam {}: paper {}, student {}, {} -> {} by user {}",
                exam.getId(), paper.getId(), student.getId(),
                oldAbsent ? "absent" : oldMarks == null ? "not entered" : oldMarks.toPlainString(),
                newMarks.toPlainString(), me);

        // After commit, to the same people told at publication.
        events.publishEvent(new SystemEvents.ResultCorrected(
                exam.getSchoolId(), exam.getId(), exam.getName(), student.getId(), paper.getSubject().getName()));

        return new MarkCorrectionDtos.Outcome(entry(correction, names(List.of(me))),
                resultService.studentResult(exam.getUuid(), student.getUuid()));
    }

    /** Every correction on an exam, oldest first. */
    @Transactional(readOnly = true)
    public List<MarkCorrectionDtos.Entry> history(UUID examId) {
        Exam exam = exams.find(examId);
        List<MarkCorrection> all = corrections.findForExam(exam.getId());
        Map<Long, String> names = names(all.stream().map(MarkCorrection::getCorrectedBy).toList());
        return all.stream().map(c -> entry(c, names)).toList();
    }

    private static MarkCorrectionDtos.Entry entry(MarkCorrection c, Map<Long, String> names) {
        ExamResult r = c.getExamResult();
        String old = c.isOldAbsent() ? "Absent" : c.getOldMarks() == null ? "Not entered" : c.getOldMarks().toPlainString();
        return new MarkCorrectionDtos.Entry(c.getUuid(), r.getStudent().getUuid(), r.getStudent().fullName(),
                r.getExamSchedule().getSubject().getUuid(), r.getExamSchedule().getSubject().getName(),
                old, c.getNewMarks().toPlainString(), c.getReason(), names.get(c.getCorrectedBy()), c.getCorrectedAt());
    }

    private Map<Long, String> names(List<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        for (User user : users.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList())) {
            names.put(user.getId(), user.fullName());
        }
        return names;
    }
}

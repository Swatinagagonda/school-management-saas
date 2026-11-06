package com.schoolmanagement.exams;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.exams.dto.StudentExamResult;
import com.schoolmanagement.people.enrollment.EnrollmentStatus;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.dto.ClassResultResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.exams.dto.SubjectResultResponse;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Results: totals, percentages, grades and ranks (EXM-5, EXM-7, EXM-8).
 *
 * <p><strong>Nothing here is stored.</strong> Every figure is derived from
 * {@code exam_results} on read. Storing totals would mean invalidating them on
 * every marks edit, and a marksheet that disagrees with the marks it came from
 * is the worst failure this module could have. If it ever becomes a
 * performance problem a materialised view is the honest answer, because it is
 * refreshable and admits to being a cache.
 *
 * <p>Ranks are computed in Java rather than with a SQL window function. The
 * ranking set is one section -- forty students at most -- and the marks are
 * already in memory for the marksheet. A window function would mean a second
 * native query, and native SQL bypasses Hibernate's tenant filter, leaving
 * only the PostgreSQL policy between a mistake and a cross-tenant leak. Not a
 * trade worth making to sort forty numbers.
 */
@Service
public class ResultService {

    private final ExamService examService;
    private final ExamScheduleRepository scheduleRepository;
    private final ExamResultRepository resultRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final AcademicStructureService academics;
    private final GradingService grading;
    private final CurrentUser currentUser;
    private final ExamRepository examRepository;

    public ResultService(ExamService examService,
                         ExamScheduleRepository scheduleRepository,
                         ExamResultRepository resultRepository,
                         EnrollmentRepository enrollmentRepository,
                         StudentRepository studentRepository,
                         AcademicStructureService academics,
                         GradingService grading,
                         CurrentUser currentUser,
                         ExamRepository examRepository) {
        this.examService = examService;
        this.scheduleRepository = scheduleRepository;
        this.resultRepository = resultRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.academics = academics;
        this.grading = grading;
        this.currentUser = currentUser;
        this.examRepository = examRepository;
    }

    /** Permission that distinguishes staff from a family viewing their own child. */
    private static final String STAFF_PERMISSION = "result:read";

    // =====================================================================
    // Class results
    // =====================================================================

    /**
     * Every student's result for one section, ranked (EXM-7).
     *
     * <p>Built from two queries regardless of class size: the enrolments, then
     * every mark for every paper of that class. Asking per student would be an
     * N+1 on the screen that shows the whole cohort.
     */
    @Transactional(readOnly = true)
    public ClassResultResponse classResults(UUID examId, UUID sectionId) {
        Exam exam = examService.find(examId);
        Section section = academics.findSection(sectionId);
        // The exam's own school year, so an earlier year's exam shows that year's class (owner, 2026-11-06).
        AcademicSession session = exam.getSession();

        requirePublishedOrStaff(exam);

        List<Enrollment> enrolled =
                enrollmentRepository.findEnrolledInSection(section.getId(), session.getId());

        List<StudentResultResponse> results = computeFor(exam, section, enrolled);

        int passed = (int) results.stream().filter(StudentResultResponse::passed).count();

        BigDecimal averageTotal = BigDecimal.ZERO;
        int counted = 0;
        BigDecimal highest = BigDecimal.ZERO;

        for (StudentResultResponse result : results) {
            BigDecimal percentage = new BigDecimal(result.percentage());
            if (result.subjectsPassed() + result.subjectsFailed() > 0) {
                averageTotal = averageTotal.add(percentage);
                counted++;
            }
            if (percentage.compareTo(highest) > 0) {
                highest = percentage;
            }
        }

        String classAverage = counted == 0
                ? "0.00"
                : averageTotal.divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP)
                        .toPlainString();

        return new ClassResultResponse(
                exam.getUuid(), exam.getName(),
                section.getSchoolClass().getName(), section.getName(),
                exam.isPublished(), results.size(), passed,
                classAverage, highest.toPlainString(), results);
    }

    // =====================================================================
    // One student
    // =====================================================================

    @Transactional(readOnly = true)
    public StudentResultResponse studentResult(UUID examId, UUID studentId) {
        Exam exam = examService.find(examId);
        // The class the student was in that year, not this year's (owner, 2026-11-06).
        AcademicSession session = exam.getSession();

        requirePublishedOrStaff(exam);

        Student student = studentRepository.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));

        Enrollment enrollment = enrollmentRepository
                .findByStudentIdAndSessionId(student.getId(), session.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "%s was not in a class in %s, so they have no result"
                                .formatted(student.fullName(), session.getName())));

        // The rank only means something against the peer group, so the whole
        // section is computed and this student's row picked out. A student who
        // left during that year is still counted, so their own result shows.
        List<Enrollment> peers = new ArrayList<>(enrollmentRepository.findEnrolledInSection(
                enrollment.getSection().getId(), session.getId()));
        if (peers.stream().noneMatch(peer -> peer.getId().equals(enrollment.getId()))) {
            peers.add(enrollment);
        }

        return computeFor(exam, enrollment.getSection(), peers).stream()
                .filter(result -> result.studentId().equals(student.getUuid()))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No result for %s in %s".formatted(student.fullName(), exam.getName())));
    }

    /**
     * Every published exam a student sat, in every school year they were placed, newest first, with their
     * percentage, grade and outcome (owner, 2026-11-06: a former student's marks can still be found). Worked
     * out against that year's class, with the student counted even if they have since left it.
     */
    @Transactional(readOnly = true)
    public List<StudentExamResult> studentHistory(UUID studentId) {
        Student student = studentRepository.findByUuid(studentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        List<StudentExamResult> history = new ArrayList<>();
        for (Enrollment placed : enrollmentRepository.findByStudentIdOrderByEnrolledOnDesc(student.getId())) {
            if (placed.getStatus() == EnrollmentStatus.TRANSFERRED_OUT) {
                continue; // moved to another section that year; their marks are counted there
            }
            Section section = placed.getSection();
            List<Enrollment> peers = new ArrayList<>(
                    enrollmentRepository.findEnrolledInSection(section.getId(), placed.getSession().getId()));
            if (peers.stream().noneMatch(peer -> peer.getId().equals(placed.getId()))) {
                peers.add(placed);
            }
            for (Exam exam : examRepository.findPublishedForClass(placed.getSession().getId(), section.getSchoolClass().getId())) {
                computeFor(exam, section, peers).stream()
                        .filter(result -> result.studentId().equals(student.getUuid()))
                        .findFirst()
                        .ifPresent(result -> history.add(new StudentExamResult(
                                exam.getUuid(), exam.getName(), placed.getSession().getName(),
                                section.getSchoolClass().getName(), section.getName(), section.getUuid(),
                                result.percentage(), result.grade(), result.outcome())));
            }
        }
        return history;
    }

    // =====================================================================
    // The computation
    // =====================================================================

    private List<StudentResultResponse> computeFor(Exam exam, Section section,
                                                   List<Enrollment> enrolled) {
        if (enrolled.isEmpty()) {
            return List.of();
        }

        List<ExamSchedule> papers = scheduleRepository.findForExamAndClass(
                exam.getId(), section.getSchoolClass().getId());

        if (papers.isEmpty()) {
            return List.of();
        }

        Map<Long, Map<Long, ExamResult>> byStudent = new HashMap<>();
        resultRepository.findForSchedules(papers.stream().map(ExamSchedule::getId).toList())
                .forEach(result -> byStudent
                        .computeIfAbsent(result.getStudent().getId(), key -> new HashMap<>())
                        .put(result.getExamSchedule().getId(), result));

        List<GradeBand> bands = grading.allBands();

        List<Computed> computed = new ArrayList<>();
        for (Enrollment enrollment : enrolled) {
            computed.add(compute(exam, section, enrollment, papers,
                    byStudent.getOrDefault(enrollment.getStudent().getId(), Map.of()),
                    bands, enrolled.size()));
        }

        assignRanks(computed);

        return computed.stream().map(Computed::response).toList();
    }

    private Computed compute(Exam exam, Section section, Enrollment enrollment,
                             List<ExamSchedule> papers, Map<Long, ExamResult> marks,
                             List<GradeBand> bands, int sectionSize) {

        List<SubjectResultResponse> subjects = new ArrayList<>();
        BigDecimal obtained = BigDecimal.ZERO;
        BigDecimal maximum = BigDecimal.ZERO;
        int passed = 0;
        int failed = 0;
        int absent = 0;

        for (ExamSchedule paper : papers) {
            ExamResult result = marks.get(paper.getId());

            boolean isAbsent = result != null && result.isAbsent();
            BigDecimal scored = result == null ? null : result.getMarksObtained();

            if (isAbsent) {
                absent++;
            } else if (scored != null) {
                obtained = obtained.add(scored);
                // Only papers actually sat count towards the denominator.
                // Including an unsat paper would make an illness look like a
                // failure, which is the whole reason absent is not zero.
                maximum = maximum.add(paper.getMaxMarks());

                if (paper.isPass(scored)) {
                    passed++;
                } else {
                    failed++;
                }
            }

            BigDecimal subjectPercentage = scored == null
                    ? null
                    : percentage(scored, paper.getMaxMarks());

            subjects.add(new SubjectResultResponse(
                    paper.getSubject().getUuid(),
                    paper.getSubject().getName(),
                    paper.getSubject().getCode(),
                    paper.getMaxMarks().toPlainString(),
                    paper.getPassingMarks().toPlainString(),
                    scored == null ? null : scored.toPlainString(),
                    isAbsent,
                    scored == null ? null : paper.isPass(scored),
                    subjectPercentage == null ? null : subjectPercentage.toPlainString(),
                    subjectPercentage == null
                            ? null
                            : grading.gradeFor(bands, subjectPercentage)
                                    .map(GradeBand::getGrade).orElse(null),
                    result == null ? null : result.getRemarks()));
        }

        BigDecimal overall = maximum.signum() == 0
                ? BigDecimal.ZERO
                : percentage(obtained, maximum);

        // A child with no marks entered yet has no result, not the bottom
        // grade: 0% would otherwise land in the lowest band and print an F.
        boolean hasMarks = passed + failed > 0;
        Optional<GradeBand> band = hasMarks ? grading.gradeFor(bands, overall) : Optional.empty();

        // Pass, fail, incomplete (a paper marked absent) or no marks: one rule.
        ResultOutcome outcome = ResultOutcome.of(passed, failed, absent,
                band.map(GradeBand::isPassing).orElse(true));

        StudentResultResponse response = new StudentResultResponse(
                enrollment.getStudent().getUuid(),
                enrollment.getStudent().fullName(),
                enrollment.getStudent().getAdmissionNumber(),
                section.getSchoolClass().getName(),
                section.getName(),
                exam.getName(),
                subjects,
                obtained.toPlainString(),
                maximum.toPlainString(),
                overall.toPlainString(),
                band.map(GradeBand::getGrade).orElse(null),
                outcome == ResultOutcome.PASS,
                outcome,
                passed, failed, absent,
                null, null,
                sectionSize,
                exam.isPublished());

        // Ranked only with every paper sat: an incomplete result has no
        // position until the missing paper is entered, and so moves nobody.
        return new Computed(response, overall, outcome.ranked());
    }

    /**
     * Assigns ranks, sharing a position on a tie (EXM-7).
     *
     * <p>Standard competition ranking: two students on 92% are both 1st and
     * the next is 3rd. Handing out 1st and 2nd arbitrarily between equal marks
     * is the kind of thing parents notice and dispute.
     *
     * <p>Students with no countable marks are left unranked rather than placed
     * last: a child who missed every paper has not come bottom of the class,
     * they simply have no result. So is a child with any paper marked absent
     * (an incomplete result, owner decision): they are ranked once the missing
     * marks are entered, and until then the others are ranked among those who
     * sat every paper.
     */
    private void assignRanks(List<Computed> computed) {
        List<Computed> rankable = computed.stream()
                .filter(Computed::ranked)
                .sorted(Comparator.comparing(Computed::percentage).reversed())
                .toList();

        int position = 0;
        int index = 0;
        BigDecimal previous = null;

        for (Computed entry : rankable) {
            index++;
            if (previous == null || entry.percentage().compareTo(previous) != 0) {
                position = index;
                previous = entry.percentage();
            }
            entry.rank = position;
        }

        for (Computed entry : computed) {
            entry.response = withRank(entry.response, entry.rank);
        }
    }

    private StudentResultResponse withRank(StudentResultResponse base, Integer rank) {
        return new StudentResultResponse(
                base.studentId(), base.studentName(), base.admissionNumber(),
                base.className(), base.sectionName(), base.examName(), base.subjects(),
                base.totalMarks(), base.totalMaxMarks(), base.percentage(), base.grade(),
                base.passed(), base.outcome(), base.subjectsPassed(), base.subjectsFailed(),
                base.subjectsAbsent(),
                rank,
                // Class rank equals section rank in v1.0: results are always
                // requested per section, and computing a whole-class ranking
                // would mean loading every section of the grade on a screen
                // that shows one. EXM-10's cumulative reports are where that
                // belongs.
                rank,
                base.sectionSize(), base.published());
    }

    private BigDecimal percentage(BigDecimal obtained, BigDecimal maximum) {
        if (maximum.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return obtained.multiply(BigDecimal.valueOf(100))
                .divide(maximum, 2, RoundingMode.HALF_UP);
    }

    /**
     * EXM-8: unpublished results are staff-only.
     *
     * <p>A teacher mid-entry has a half-finished grid. A parent seeing it
     * would read a missing mark as a zero.
     */
    private void requirePublishedOrStaff(Exam exam) {
        if (exam.isPublished()) {
            return;
        }
        if (!currentUser.has(STAFF_PERMISSION)) {
            // 404 rather than 403: confirming that an unpublished exam exists
            // tells a parent results are coming, which the school may not want
            // announced yet.
            throw new ResourceNotFoundException(
                    "No published results found for this exam");
        }
    }

    /** A result plus the scratch values ranking needs. */
    private static final class Computed {

        private StudentResultResponse response;
        private final BigDecimal percentage;
        private final boolean ranked;
        private Integer rank;

        private Computed(StudentResultResponse response, BigDecimal percentage, boolean ranked) {
            this.response = response;
            this.percentage = percentage;
            this.ranked = ranked;
        }

        private StudentResultResponse response() {
            return response;
        }

        private BigDecimal percentage() {
            return percentage;
        }

        private boolean ranked() {
            return ranked;
        }
    }
}

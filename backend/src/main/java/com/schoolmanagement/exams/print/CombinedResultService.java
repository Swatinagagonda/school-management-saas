package com.schoolmanagement.exams.print;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.Exam;
import com.schoolmanagement.exams.ExamSchedule;
import com.schoolmanagement.exams.ExamScheduleRepository;
import com.schoolmanagement.exams.GradeBand;
import com.schoolmanagement.exams.GradingService;
import com.schoolmanagement.exams.ResultOutcome;
import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.exams.dto.SubjectResultResponse;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The combined result card (STEP 2F-b, EXM-10): several published exams of
 * the session on one card per student, each counted by its weightage.
 *
 * <p>For each subject, every exam's mark is scaled to its weightage and the
 * sum divided by the weightage of the exams that have a mark in it, so the
 * combined mark is out of 100. Half-Yearly (40) 72/100 and Final (60) 81/100
 * make 28.8 + 48.6 = 77.4. When the chosen weightages add up to 100 that is
 * the plain weighted sum; when they do not, it is the weighted average and
 * the card says so. A subject one exam did not set is combined over the exams
 * that did, so it is not marked down for a paper that never existed. The pass
 * mark is combined the same way, and a subject passes when its combined mark
 * reaches it (owner decisions, 2026-10-06).
 *
 * <p>The per-exam figures come from {@link ResultService}, so a mark here is
 * the mark on that exam's marksheet; and the overall result is the shared
 * {@link ResultOutcome} rule: any included paper marked Absent makes the card
 * Incomplete, with no pass, fail or position.
 *
 * <p>Nothing is stored. <strong>Fee status is never read here</strong>
 * ({@code FeeStatusNeverBlocksTest}).
 */
@Service
public class CombinedResultService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    /** Working precision for the weighted sums; printed figures are rounded to 2 places. */
    private static final int WORKING_SCALE = 10;

    private final ExamPrintService prints;
    private final ResultService results;
    private final ExamScheduleRepository schedules;
    private final AcademicStructureService academics;
    private final EnrollmentRepository enrollments;
    private final GradingService grading;

    public CombinedResultService(ExamPrintService prints, ResultService results,
                                 ExamScheduleRepository schedules,
                                 AcademicStructureService academics, EnrollmentRepository enrollments,
                                 GradingService grading) {
        this.prints = prints;
        this.results = results;
        this.schedules = schedules;
        this.academics = academics;
        this.enrollments = enrollments;
        this.grading = grading;
    }

    /**
     * The combined result for a section, or for one student in it.
     *
     * @param examIds the exams to combine: published, this session's, with a
     *                weightage above 0
     */
    @Transactional(readOnly = true)
    public ExamPrints.CombinedResult combined(UUID sectionId, List<UUID> examIds, UUID studentId) {
        if (examIds == null || examIds.isEmpty()) {
            throw new BusinessRuleException("Choose at least one exam to combine");
        }
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();

        // ------------------------------------------------- the chosen exams
        List<Exam> chosen = new ArrayList<>();
        for (UUID id : new LinkedHashSet<>(examIds)) {
            Exam exam = prints.requirePublished(id);
            if (!exam.getSession().getId().equals(session.getId())) {
                throw new BusinessRuleException(
                        "%s is from another session; a result card combines one session's exams".formatted(exam.getName()));
            }
            if (exam.getWeightage().signum() == 0) {
                throw new BusinessRuleException(
                        "%s has a weightage of 0, so it adds nothing to a combined result".formatted(exam.getName()));
            }
            chosen.add(exam);
        }
        chosen.sort(Comparator.comparing(Exam::getStartDate).thenComparing(Exam::getName));

        // Each exam's papers for this class; an exam with none is left out.
        Map<Long, Map<UUID, ExamSchedule>> papers = new HashMap<>();
        List<Exam> used = new ArrayList<>();
        List<String> leftOut = new ArrayList<>();
        Map<UUID, String> subjectNames = new LinkedHashMap<>();
        for (Exam exam : chosen) {
            Map<UUID, ExamSchedule> bySubject = new LinkedHashMap<>();
            for (ExamSchedule p : schedules.findForExamAndClass(exam.getId(), section.getSchoolClass().getId())) {
                bySubject.put(p.getSubject().getUuid(), p);
                subjectNames.putIfAbsent(p.getSubject().getUuid(), p.getSubject().getName());
            }
            if (bySubject.isEmpty()) {
                leftOut.add(exam.getName());
            } else {
                papers.put(exam.getId(), bySubject);
                used.add(exam);
            }
        }
        if (used.isEmpty()) {
            throw new BusinessRuleException("None of the chosen exams has papers for %s"
                    .formatted(section.getSchoolClass().getName()));
        }

        BigDecimal weightTotal = used.stream().map(Exam::getWeightage).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<ExamPrints.NotSetNote> notSet = new ArrayList<>();
        subjectNames.forEach((subjectId, name) -> {
            List<String> missing = used.stream()
                    .filter(e -> !papers.get(e.getId()).containsKey(subjectId))
                    .map(Exam::getName).toList();
            if (!missing.isEmpty()) {
                notSet.add(new ExamPrints.NotSetNote(name, missing));
            }
        });

        // ------------------------------------- every exam's results, shared
        Map<Long, Map<UUID, Map<UUID, SubjectResultResponse>>> marks = new HashMap<>();
        for (Exam exam : used) {
            Map<UUID, Map<UUID, SubjectResultResponse>> byStudent = new HashMap<>();
            for (StudentResultResponse r : results.classResults(exam.getUuid(), sectionId).results()) {
                Map<UUID, SubjectResultResponse> bySubject = new HashMap<>();
                r.subjects().forEach(s -> bySubject.put(s.subjectId(), s));
                byStudent.put(r.studentId(), bySubject);
            }
            marks.put(exam.getId(), byStudent);
        }

        List<Enrollment> enrolled = enrollments.findEnrolledInSection(section.getId(), session.getId());
        List<GradeBand> bands = grading.allBands();
        boolean showPosition = prints.settingsEntity().isShowPositionOnMarksheet();

        LocalDate from = session.getStartDate();
        LocalDate to = used.stream().map(e -> prints.attendanceEnd(e, section)).max(LocalDate::compareTo).orElse(from);
        ExamPrintService.Attendance register = prints.attendance(from, to);

        // ------------------------------------------------------ the cards
        List<Card> cards = new ArrayList<>();
        for (Enrollment e : enrolled) {
            UUID student = e.getStudent().getUuid();
            List<ExamPrints.CombinedSubject> subjects = new ArrayList<>();
            int passed = 0;
            int failed = 0;
            int absent = 0;
            BigDecimal total = BigDecimal.ZERO;
            int counted = 0;

            for (Map.Entry<UUID, String> subject : subjectNames.entrySet()) {
                Combined c = combine(subject.getKey(), used, papers, marks, student);
                Optional<GradeBand> band = c.obtained == null ? Optional.empty() : grading.gradeFor(bands, c.obtained);
                Boolean pass = c.obtained == null ? null : c.obtained.compareTo(c.minimum) >= 0;
                if (c.absent) {
                    absent++;
                } else if (pass != null) {
                    if (pass) {
                        passed++;
                    } else {
                        failed++;
                    }
                    total = total.add(c.obtained);
                    counted++;
                }
                subjects.add(new ExamPrints.CombinedSubject(subject.getKey(), subject.getValue(), c.marks,
                        text(c.obtained), c.obtained == null ? null : "100.00", text(c.minimum), pass, c.absent,
                        band.map(GradeBand::getGrade).orElse(null), band.map(GradeBand::getRemarks).orElse(null)));
            }

            BigDecimal outOf = HUNDRED.multiply(BigDecimal.valueOf(counted));
            BigDecimal percentage = counted == 0 ? BigDecimal.ZERO.setScale(2)
                    : total.multiply(HUNDRED).divide(outOf, 2, RoundingMode.HALF_UP);
            // No marks, no grade: 0% would otherwise print the lowest band.
            Optional<GradeBand> band = counted == 0 ? Optional.empty() : grading.gradeFor(bands, percentage);
            ResultOutcome outcome = ResultOutcome.of(passed, failed, absent, band.map(GradeBand::isPassing).orElse(true));

            ExamPrintService.Attendance.Line line = register.of(e);
            cards.add(new Card(new ExamPrints.CombinedCard(student, e.getStudent().fullName(),
                    e.getStudent().getAdmissionNumber(), e.getRollNumber(), ExamPrintService.photoPath(e.getStudent()),
                    subjects, total.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    outOf.setScale(2).toPlainString(), percentage.toPlainString(),
                    band.map(GradeBand::getGrade).orElse(null), band.map(GradeBand::getRemarks).orElse(null),
                    outcome, null, enrolled.size(), line.attended(), line.workingDays(), line.recordedDays(),
                    line.countedFrom()), percentage, outcome.ranked()));
        }
        if (showPosition) {
            rank(cards);
        }

        List<ExamPrints.CombinedCard> out = cards.stream().map(c -> c.card)
                .filter(c -> studentId == null || c.studentId().equals(studentId)).toList();
        if (studentId != null && out.isEmpty()) {
            throw new ResourceNotFoundException("That student is not in this section");
        }

        List<ExamPrints.CombinedExam> examColumns = used.stream()
                .map(e -> new ExamPrints.CombinedExam(e.getUuid(), e.getName(), e.getWeightage().toPlainString()))
                .toList();
        return new ExamPrints.CombinedResult(prints.letterhead(), session.getName(),
                section.getSchoolClass().getName(), section.getName(), examColumns,
                weightTotal.toPlainString(), weightTotal.compareTo(HUNDRED) != 0, notSet, leftOut,
                showPosition, from, to, out);
    }

    /** One subject for one student, over the exams that set it. */
    private Combined combine(UUID subjectId, List<Exam> used, Map<Long, Map<UUID, ExamSchedule>> papers,
                             Map<Long, Map<UUID, Map<UUID, SubjectResultResponse>>> marks, UUID student) {
        List<ExamPrints.CombinedMark> row = new ArrayList<>();
        BigDecimal scored = BigDecimal.ZERO;
        BigDecimal pass = BigDecimal.ZERO;
        BigDecimal weight = BigDecimal.ZERO;
        boolean absent = false;

        for (Exam exam : used) {
            ExamSchedule paper = papers.get(exam.getId()).get(subjectId);
            if (paper == null) {
                row.add(new ExamPrints.CombinedMark(exam.getUuid(), false, null, null, false));
                continue;
            }
            SubjectResultResponse s = marks.get(exam.getId()).getOrDefault(student, Map.of()).get(subjectId);
            boolean isAbsent = s != null && s.absent();
            String obtained = s == null ? null : s.marksObtained();
            row.add(new ExamPrints.CombinedMark(exam.getUuid(), true, obtained,
                    paper.getMaxMarks().toPlainString(), isAbsent));
            if (isAbsent) {
                absent = true;
            } else if (obtained != null) {
                // Only papers with a mark count, as on each exam's own result:
                // one not entered is left out, not read as a zero.
                BigDecimal w = exam.getWeightage();
                scored = scored.add(new BigDecimal(obtained).multiply(w)
                        .divide(paper.getMaxMarks(), WORKING_SCALE, RoundingMode.HALF_UP));
                pass = pass.add(paper.getPassingMarks().multiply(w)
                        .divide(paper.getMaxMarks(), WORKING_SCALE, RoundingMode.HALF_UP));
                weight = weight.add(w);
            }
        }
        if (absent || weight.signum() == 0) {
            return new Combined(row, null, weight.signum() == 0 ? null : outOf100(pass, weight), absent);
        }
        return new Combined(row, outOf100(scored, weight), outOf100(pass, weight), false);
    }

    private static BigDecimal outOf100(BigDecimal weighted, BigDecimal weight) {
        return weighted.multiply(HUNDRED).divide(weight, 2, RoundingMode.HALF_UP);
    }

    /** Competition ranking by combined percentage among ranked results: 1, 1, 3. */
    private static void rank(List<Card> cards) {
        List<Card> rankable = cards.stream().filter(c -> c.ranked)
                .sorted(Comparator.comparing((Card c) -> c.percentage).reversed()).toList();
        int position = 0;
        int index = 0;
        BigDecimal previous = null;
        for (Card c : rankable) {
            index++;
            if (previous == null || c.percentage.compareTo(previous) != 0) {
                position = index;
                previous = c.percentage;
            }
            c.card = withPosition(c.card, position);
        }
    }

    private static ExamPrints.CombinedCard withPosition(ExamPrints.CombinedCard c, int position) {
        return new ExamPrints.CombinedCard(c.studentId(), c.name(), c.admissionNumber(), c.rollNumber(), c.photoUrl(),
                c.subjects(), c.totalObtained(), c.totalMarks(), c.percentage(), c.grade(), c.remark(), c.outcome(),
                position, c.sectionSize(), c.attended(), c.workingDays(), c.recordedDays(), c.countedFrom());
    }

    private static String text(BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private record Combined(List<ExamPrints.CombinedMark> marks, BigDecimal obtained, BigDecimal minimum,
                            boolean absent) {
    }

    private static final class Card {
        private ExamPrints.CombinedCard card;
        private final BigDecimal percentage;
        private final boolean ranked;

        private Card(ExamPrints.CombinedCard card, BigDecimal percentage, boolean ranked) {
            this.card = card;
            this.percentage = percentage;
            this.ranked = ranked;
        }
    }
}

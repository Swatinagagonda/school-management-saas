package com.schoolmanagement.exams;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.MarksSheetResponse;
import com.schoolmanagement.exams.dto.MarksSheetRow;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.exams.dto.SaveMarksResponse;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Entering marks (EXM-3, EXM-4).
 *
 * <p>The grid is per paper and per section: a teacher marks one subject for
 * one register at a time, which is how marking actually happens. Saving is
 * idempotent, guaranteed by {@code uq_exam_results} -- a teacher who corrects
 * one mark and re-saves must not produce a second row for the other
 * thirty-nine.
 *
 * <p>Two validations matter more than the rest. Marks must fall within
 * {@code 0..maxMarks}, which no CHECK constraint can express because the upper
 * bound lives on the parent paper. And <strong>absent is not zero</strong>:
 * they are different facts about a child, and conflating them would quietly
 * punish an illness in every average.
 */
@Service
public class MarksService {

    private static final Logger log = LoggerFactory.getLogger(MarksService.class);

    private final ExamService examService;
    private final ExamResultRepository resultRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AcademicStructureService academics;
    private final MarksAuthorizer authorizer;
    private final CurrentUser currentUser;

    public MarksService(ExamService examService,
                        ExamResultRepository resultRepository,
                        EnrollmentRepository enrollmentRepository,
                        AcademicStructureService academics,
                        MarksAuthorizer authorizer,
                        CurrentUser currentUser) {
        this.examService = examService;
        this.resultRepository = resultRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.academics = academics;
        this.authorizer = authorizer;
        this.currentUser = currentUser;
    }

    /**
     * The entry grid for one paper and one section, pre-filled.
     *
     * <p>Pre-filling is the point: a teacher fixing one mark must see the rest
     * as they already are, not a blank sheet that would wipe them on save.
     */
    @Transactional(readOnly = true)
    public MarksSheetResponse marksSheet(UUID scheduleId, UUID sectionId) {
        ExamSchedule schedule = examService.findSchedule(scheduleId);
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();

        requireSectionBelongsToPaper(section, schedule);
        authorizer.requireCanEnterMarks(section, schedule.getSubject(), session);

        List<Enrollment> enrolled =
                enrollmentRepository.findEnrolledInSection(section.getId(), session.getId());

        Map<Long, ExamResult> existing = new HashMap<>();
        resultRepository.findForSchedule(schedule.getId())
                .forEach(result -> existing.put(result.getStudent().getId(), result));

        List<MarksSheetRow> rows = enrolled.stream().map(enrollment -> {
            ExamResult result = existing.get(enrollment.getStudent().getId());

            return new MarksSheetRow(
                    enrollment.getStudent().getUuid(),
                    enrollment.getStudent().getAdmissionNumber(),
                    enrollment.getStudent().fullName(),
                    enrollment.getRollNumber(),
                    // Null when nothing has been entered. NOT defaulted to 0,
                    // which would be indistinguishable from a real zero.
                    result == null || result.getMarksObtained() == null
                            ? null
                            : result.getMarksObtained().toPlainString(),
                    result != null && result.isAbsent(),
                    result == null ? null : result.getRemarks(),
                    result == null || !result.counts() ? null : result.isPass());
        }).toList();

        boolean editable = schedule.getExam().acceptsMarks();

        return new MarksSheetResponse(
                schedule.getUuid(),
                schedule.getExam().getName(),
                schedule.getSchoolClass().getName(),
                section.getName(),
                schedule.getSubject().getName(),
                schedule.getMaxMarks().toPlainString(),
                schedule.getPassingMarks().toPlainString(),
                editable,
                editable ? null
                        : "%s has been published; marks are now read-only"
                                .formatted(schedule.getExam().getName()),
                rows);
    }

    /**
     * Saves a whole grid in one transaction.
     *
     * <p>All or nothing on purpose. A partial save would leave a grid where
     * some students are marked and some are not, and no teacher could tell
     * which by looking.
     */
    @Transactional
    public SaveMarksResponse save(SaveMarksRequest request, UUID sectionId) {
        ExamSchedule schedule = examService.findSchedule(request.scheduleId());
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();

        requireSectionBelongsToPaper(section, schedule);
        authorizer.requireCanEnterMarks(section, schedule.getSubject(), session);

        // EXM-8: published results are read-only. A number a family has
        // already seen is a commitment.
        if (!schedule.getExam().acceptsMarks()) {
            throw new BusinessRuleException(
                    "%s has been published and its marks can no longer be changed"
                            .formatted(schedule.getExam().getName()));
        }

        // Only students enrolled in THIS section may be marked. The ids come
        // from the caller and cannot be trusted merely because the paper
        // check passed.
        Map<UUID, Student> permitted = new LinkedHashMap<>();
        enrollmentRepository.findEnrolledInSection(section.getId(), session.getId())
                .forEach(enrollment ->
                        permitted.put(enrollment.getStudent().getUuid(), enrollment.getStudent()));

        if (permitted.isEmpty()) {
            throw new BusinessRuleException(
                    "%s has no enrolled students, so there is no grid to mark"
                            .formatted(section.displayName()));
        }

        validate(request.marks(), permitted, schedule, section);

        Map<Long, ExamResult> existing = new HashMap<>();
        resultRepository.findForSchedule(schedule.getId())
                .forEach(result -> existing.put(result.getStudent().getId(), result));

        Long enteredBy = currentUser.id();
        int created = 0;
        int updated = 0;
        List<ExamResult> toSave = new ArrayList<>();

        for (MarkEntry entry : request.marks()) {
            Student student = permitted.get(entry.studentId());
            ExamResult result = existing.get(student.getId());

            if (result == null) {
                result = new ExamResult(schedule, student);
                created++;
            } else {
                updated++;
            }

            if (entry.absent()) {
                result.markAbsent(entry.remarks(), enteredBy);
            } else {
                result.award(entry.marksObtained(), entry.remarks(), enteredBy);
            }
            toSave.add(result);
        }

        resultRepository.saveAll(toSave);

        log.info("Marks for paper {} section {}: {} created, {} updated",
                schedule.getId(), section.getId(), created, updated);

        return summarise(schedule, toSave, created, updated);
    }

    /**
     * Rejects a grid before anything is written.
     *
     * <p>Checked up front rather than row by row so a single bad mark does not
     * leave half a grid saved.
     */
    private void validate(List<MarkEntry> entries, Map<UUID, Student> permitted,
                          ExamSchedule schedule, Section section) {
        Set<UUID> seen = new HashSet<>();

        for (MarkEntry entry : entries) {
            if (entry.studentId() == null) {
                throw new BusinessRuleException("Every row must name a student");
            }
            if (!seen.add(entry.studentId())) {
                // The last row would silently win and the teacher would never
                // learn which mark was recorded.
                throw new BusinessRuleException(
                        "The same student appears twice in this grid");
            }
            if (!permitted.containsKey(entry.studentId())) {
                // Same wording whether the student is in another section of
                // this school or does not exist: distinguishing them would
                // confirm records the caller cannot see.
                throw new BusinessRuleException(
                        "One or more students are not enrolled in %s"
                                .formatted(section.displayName()));
            }

            if (entry.absent()) {
                if (entry.marksObtained() != null) {
                    throw new BusinessRuleException(
                            "A student marked absent cannot also have marks");
                }
                continue;
            }

            if (entry.marksObtained() == null) {
                throw new BusinessRuleException(
                        "Enter a mark, or tick absent. A blank is neither.");
            }
            // EXM-4's upper bound. No CHECK constraint can reach maxMarks on
            // the parent paper, so this is the only place it is enforced.
            if (!schedule.accepts(entry.marksObtained())) {
                throw new BusinessRuleException(
                        "%s is outside 0-%s for this paper".formatted(
                                entry.marksObtained().toPlainString(),
                                schedule.getMaxMarks().toPlainString()));
            }
        }
    }

    private SaveMarksResponse summarise(ExamSchedule schedule, List<ExamResult> saved,
                                        int created, int updated) {
        int absent = 0;
        int passed = 0;
        int failed = 0;
        BigDecimal highest = null;
        BigDecimal total = BigDecimal.ZERO;
        int counted = 0;

        for (ExamResult result : saved) {
            if (!result.counts()) {
                absent++;
                continue;
            }
            counted++;
            total = total.add(result.getMarksObtained());

            if (highest == null || result.getMarksObtained().compareTo(highest) > 0) {
                highest = result.getMarksObtained();
            }
            if (result.isPass()) {
                passed++;
            } else {
                failed++;
            }
        }

        // Averaged over students who sat the paper, not over everyone --
        // including absentees would drag the class average down for a reason
        // that has nothing to do with performance.
        String average = counted == 0
                ? "0.00"
                : total.divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP)
                        .toPlainString();

        return new SaveMarksResponse(
                schedule.getUuid(), created, updated, absent, passed, failed,
                highest == null ? "0.00" : highest.toPlainString(),
                average);
    }

    /**
     * A paper belongs to a class; a section belongs to a class. This checks
     * they line up, so marks for Grade 5's paper cannot be entered against a
     * Grade 6 register.
     */
    private void requireSectionBelongsToPaper(Section section, ExamSchedule schedule) {
        if (!section.getSchoolClass().getId().equals(schedule.getSchoolClass().getId())) {
            throw new ResourceNotFoundException(
                    "That paper is not set for %s".formatted(section.displayName()));
        }
    }
}

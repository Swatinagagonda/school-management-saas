package com.schoolmanagement.exams;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.ExamStatusRequest;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Exams and their papers (EXM-1, EXM-2, EXM-8).
 *
 * <p>Publication is the important operation here. Before it, a half-finished
 * grid is visible only to staff; after it, results are read-only and released
 * to families. That transition is one-way: a number a parent has already been
 * shown is a commitment, not a draft.
 */
@Service
public class ExamService {

    private static final Logger log = LoggerFactory.getLogger(ExamService.class);

    private final ExamRepository examRepository;
    private final ExamScheduleRepository scheduleRepository;
    private final ExamResultRepository resultRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AcademicStructureService academics;
    private final CurrentUser currentUser;

    /** EXM-8. Announces publication; knows nothing about who is told. */
    private final ApplicationEventPublisher events;

    public ExamService(ExamRepository examRepository,
                       ExamScheduleRepository scheduleRepository,
                       ExamResultRepository resultRepository,
                       EnrollmentRepository enrollmentRepository,
                       AcademicStructureService academics,
                       CurrentUser currentUser,
                       ApplicationEventPublisher events) {
        this.examRepository = examRepository;
        this.scheduleRepository = scheduleRepository;
        this.resultRepository = resultRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.academics = academics;
        this.currentUser = currentUser;
        this.events = events;
    }

    // =====================================================================
    // Exams
    // =====================================================================

    @Transactional(readOnly = true)
    public List<ExamResponse> list() {
        AcademicSession session = academics.requireCurrentSession();

        return examRepository.findForSession(session.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ExamResponse get(UUID id) {
        return toResponse(find(id));
    }

    @Transactional
    public ExamResponse create(ExamRequest request) {
        AcademicSession session = academics.requireCurrentSession();

        if (request.endDate().isBefore(request.startDate())) {
            throw new BusinessRuleException("The end date cannot be before the start date");
        }

        Exam exam = new Exam(session, request.name(), request.examType(),
                request.startDate(), request.endDate());
        if (request.weightage() != null) {
            exam.setWeightage(request.weightage());
        }

        try {
            Exam saved = examRepository.saveAndFlush(exam);
            log.info("Created exam {} ({})", saved.getId(), saved.getName());
            return toResponse(saved);
        } catch (DataIntegrityViolationException exception) {
            // uq_exams_session_name. "Mid-Term" twice in one year makes every
            // report ambiguous.
            throw DuplicateResourceException.of("Exam", "name", request.name());
        }
    }

    @Transactional
    public ExamResponse update(UUID id, ExamRequest request) {
        Exam exam = find(id);

        if (exam.isPublished()) {
            throw new BusinessRuleException(
                    "%s has been published and can no longer be edited".formatted(exam.getName()));
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new BusinessRuleException("The end date cannot be before the start date");
        }

        exam.setName(request.name());
        exam.setExamType(request.examType());
        exam.setStartDate(request.startDate());
        exam.setEndDate(request.endDate());
        if (request.weightage() != null) {
            exam.setWeightage(request.weightage());
        }

        return toResponse(examRepository.save(exam));
    }

    @Transactional
    public ExamResponse changeStatus(UUID id, ExamStatusRequest request) {
        Exam exam = find(id);

        if (request.status() == ExamStatus.PUBLISHED) {
            // Publication has its own endpoint and its own permission.
            // Allowing it through a generic status change would let anyone
            // with exam:manage release results without marks:publish.
            throw new BusinessRuleException(
                    "Use the publish endpoint to release results");
        }
        if (!exam.getStatus().canTransitionTo(request.status())) {
            throw new BusinessRuleException(
                    "%s is %s and cannot move to %s".formatted(
                            exam.getName(),
                            exam.getStatus().name().toLowerCase(),
                            request.status().name().toLowerCase()));
        }

        exam.setStatus(request.status());
        return toResponse(examRepository.save(exam));
    }

    /**
     * Releases results to families (EXM-8).
     *
     * <p>Refused when no papers exist or no marks have been entered: releasing
     * an empty result set tells every parent their child scored nothing, which
     * is worse than releasing nothing at all.
     */
    @Transactional
    public ExamResponse publish(UUID id) {
        Exam exam = find(id);

        if (exam.isPublished()) {
            throw new BusinessRuleException("%s is already published".formatted(exam.getName()));
        }

        long papers = scheduleRepository.countByExamId(exam.getId());
        if (papers == 0) {
            throw new BusinessRuleException(
                    "%s has no papers scheduled and cannot be published".formatted(exam.getName()));
        }

        long marks = resultRepository.countForExam(exam.getId());
        if (marks == 0) {
            throw new BusinessRuleException(
                    "No marks have been entered for %s. Publishing now would show every "
                            .formatted(exam.getName())
                            + "student as having no result.");
        }

        exam.publish(currentUser.id());
        log.info("Published exam {} ({} papers, {} marks)", exam.getId(), papers, marks);

        Exam saved = examRepository.save(exam);

        // EXM-8, NOT-4. Only publication announces anything. Entering or
        // correcting marks does not: unpublished marks are a draft, and
        // announcing a draft is how a school ends up correcting a number a
        // parent has already seen.
        events.publishEvent(new SystemEvents.ResultsPublished(
                saved.getSchoolId(), saved.getId(), saved.getName()));

        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID id) {
        Exam exam = find(id);

        if (exam.isPublished()) {
            throw new BusinessRuleException(
                    "A published exam cannot be deleted. Families have already seen these results.");
        }
        if (resultRepository.countForExam(exam.getId()) > 0) {
            throw new BusinessRuleException(
                    "%s has marks entered against it and cannot be deleted".formatted(exam.getName()));
        }

        examRepository.delete(exam);
        log.info("Deleted exam {}", exam.getId());
    }

    // =====================================================================
    // Papers
    // =====================================================================

    @Transactional(readOnly = true)
    public List<ExamScheduleResponse> schedules(UUID examId) {
        Exam exam = find(examId);

        return scheduleRepository.findForExam(exam.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ExamScheduleResponse addSchedule(UUID examId, ExamScheduleRequest request) {
        Exam exam = find(examId);

        if (exam.isPublished()) {
            throw new BusinessRuleException(
                    "%s has been published; its papers can no longer change"
                            .formatted(exam.getName()));
        }
        if (request.passingMarks().compareTo(request.maxMarks()) > 0) {
            throw new BusinessRuleException("Passing marks cannot exceed maximum marks");
        }

        SchoolClass schoolClass = academics.findClass(request.classId());
        Subject subject = academics.findSubject(request.subjectId());

        // The subject must be in that class's curriculum. Scheduling a paper
        // for a subject the class does not study would produce a marksheet
        // line nobody can explain.
        academics.requireSubjectInCurriculum(schoolClass, subject);

        if (request.startTime() != null && request.endTime() != null
                && !request.endTime().isAfter(request.startTime())) {
            throw new BusinessRuleException("The end time must be after the start time");
        }

        ExamSchedule schedule = new ExamSchedule(exam, schoolClass, subject,
                request.examDate(), request.maxMarks(), request.passingMarks());
        schedule.setStartTime(request.startTime());
        schedule.setEndTime(request.endTime());
        schedule.setRoom(request.room());

        try {
            return toResponse(scheduleRepository.saveAndFlush(schedule));
        } catch (DataIntegrityViolationException exception) {
            // uq_exam_schedules: two papers for the same subject would
            // double-count it in every total.
            throw new BusinessRuleException(
                    "%s already has a %s paper for %s".formatted(
                            exam.getName(), subject.getName(), schoolClass.getName()));
        }
    }

    @Transactional
    public void deleteSchedule(UUID scheduleId) {
        ExamSchedule schedule = findSchedule(scheduleId);

        if (schedule.getExam().isPublished()) {
            throw new BusinessRuleException(
                    "This exam has been published; its papers can no longer change");
        }
        if (resultRepository.countByExamScheduleId(schedule.getId()) > 0) {
            throw new BusinessRuleException(
                    "Marks have been entered for this paper. Clear them before removing it.");
        }

        scheduleRepository.delete(schedule);
    }

    // =====================================================================
    // Shared lookups
    // =====================================================================

    public Exam find(UUID id) {
        return examRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Exam", id));
    }

    public ExamSchedule findSchedule(UUID id) {
        return scheduleRepository.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Paper", id));
    }

    // =====================================================================
    // Mapping
    // =====================================================================

    private ExamResponse toResponse(Exam exam) {
        List<ExamSchedule> papers = scheduleRepository.findForExam(exam.getId());
        long entered = resultRepository.countForExam(exam.getId());

        // Expected = for each paper, the students enrolled in that class.
        // Shown so an administrator can see entry progress before publishing
        // rather than discovering a missing subject afterwards.
        long expected = papers.stream()
                .mapToLong(paper -> enrollmentRepository.countEnrolledInClass(
                        paper.getSchoolClass().getId(), exam.getSession().getId()))
                .sum();

        return new ExamResponse(
                exam.getUuid(), exam.getName(), exam.getExamType(),
                exam.getWeightage().toPlainString(),
                exam.getStartDate(), exam.getEndDate(),
                exam.getStatus(), exam.isPublished(),
                exam.getPublishedAt() == null ? null : exam.getPublishedAt().toString(),
                papers.size(), entered, expected);
    }

    private ExamScheduleResponse toResponse(ExamSchedule schedule) {
        return new ExamScheduleResponse(
                schedule.getUuid(),
                schedule.getSchoolClass().getUuid(), schedule.getSchoolClass().getName(),
                schedule.getSubject().getUuid(), schedule.getSubject().getName(),
                schedule.getSubject().getCode(),
                schedule.getExamDate(), schedule.getStartTime(), schedule.getEndTime(),
                schedule.getMaxMarks().toPlainString(),
                schedule.getPassingMarks().toPlainString(),
                schedule.getRoom(),
                resultRepository.countByExamScheduleId(schedule.getId()),
                studentsMissing(schedule));
    }

    /**
     * Students enrolled in the paper's class with neither a mark nor an absent entry (owner, 2026-11-01: a
     * student marked absent is not missing). Read only; shown in the check before publishing.
     */
    private long studentsMissing(ExamSchedule schedule) {
        long enrolled = enrollmentRepository.countEnrolledInClass(
                schedule.getSchoolClass().getId(), schedule.getExam().getSession().getId());
        return Math.max(0, enrolled - resultRepository.countDoneForSchedule(schedule.getId()));
    }

}

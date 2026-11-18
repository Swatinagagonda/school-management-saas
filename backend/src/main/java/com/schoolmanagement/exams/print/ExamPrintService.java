package com.schoolmanagement.exams.print;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceRecordRepository;
import com.schoolmanagement.attendance.AttendanceSettings;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.ClassTeacherRemarkService;
import com.schoolmanagement.exams.Exam;
import com.schoolmanagement.exams.ExamSchedule;
import com.schoolmanagement.exams.ExamScheduleRepository;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamSettings;
import com.schoolmanagement.exams.ExamSettingsRepository;
import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.exams.dto.ClassResultResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.exams.dto.SubjectResultResponse;
import com.schoolmanagement.finance.FeePrintService;
import com.schoolmanagement.finance.dto.Letterhead;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The exam printouts (STEP 2F-a): date sheet, admit cards, marksheets and the
 * tabulation sheet with its position holders.
 *
 * <p>Results come from {@link ResultService}, so a printed marksheet can never
 * disagree with the results screen. Only published results print: a
 * half-entered grid on paper is a dispute waiting to happen.
 *
 * <p><strong>Fee status is never read here.</strong> An admit card, a
 * marksheet or the timetable is never withheld for unpaid fees
 * ({@code FeeStatusNeverBlocksTest}). The combined result card (STEP 2F-b)
 * is in {@link CombinedResultService}, which shares this class's register,
 * letterhead and position setting.
 */
@Service
public class ExamPrintService {

    private final ExamService exams;
    private final ResultService results;
    private final ExamScheduleRepository schedules;
    private final ExamSettingsRepository settingsRepository;
    private final AcademicStructureService academics;
    private final SectionRepository sections;
    private final EnrollmentRepository enrollments;
    private final AttendanceRecordRepository attendance;
    private final AttendanceCalendarService calendar;
    private final SchoolRepository schools;
    private final SchoolClock clock;
    private final ClassTeacherRemarkService remarks;

    public ExamPrintService(ExamService exams, ResultService results, ExamScheduleRepository schedules,
                            ExamSettingsRepository settingsRepository, AcademicStructureService academics,
                            SectionRepository sections, EnrollmentRepository enrollments,
                            AttendanceRecordRepository attendance, AttendanceCalendarService calendar,
                            SchoolRepository schools, SchoolClock clock, ClassTeacherRemarkService remarks) {
        this.exams = exams;
        this.results = results;
        this.schedules = schedules;
        this.settingsRepository = settingsRepository;
        this.academics = academics;
        this.sections = sections;
        this.enrollments = enrollments;
        this.attendance = attendance;
        this.calendar = calendar;
        this.schools = schools;
        this.clock = clock;
        this.remarks = remarks;
    }

    // =====================================================================
    // Settings
    // =====================================================================

    @Transactional(readOnly = true)
    public ExamPrints.Settings settings() {
        return new ExamPrints.Settings(settingsEntity().isShowPositionOnMarksheet());
    }

    @Transactional
    public ExamPrints.Settings updateSettings(ExamPrints.Settings request) {
        ExamSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseGet(ExamSettings::new);
        settings.setShowPositionOnMarksheet(request.showPositionOnMarksheet());
        settingsRepository.save(settings);
        return settings();
    }

    ExamSettings settingsEntity() {
        return settingsRepository.findFirstByOrderByIdAsc().orElseGet(ExamSettings::new);
    }

    // =====================================================================
    // Date sheet and admit cards
    // =====================================================================

    /** Every class's papers, or one class's when {@code classId} is given. */
    @Transactional(readOnly = true)
    public ExamPrints.Timetable timetable(UUID examId, UUID classId) {
        Exam exam = exams.find(examId);
        Long onlyClass = classId == null ? null : academics.findClass(classId).getId();

        Map<String, List<ExamPrints.Paper>> byClass = new LinkedHashMap<>();
        for (ExamSchedule paper : schedules.findForExam(exam.getId())) {
            if (onlyClass != null && !paper.getSchoolClass().getId().equals(onlyClass)) {
                continue;
            }
            byClass.computeIfAbsent(paper.getSchoolClass().getName(), k -> new ArrayList<>()).add(paper(paper));
        }
        List<ExamPrints.ClassPapers> classes = byClass.entrySet().stream()
                .map(e -> new ExamPrints.ClassPapers(e.getKey(), sortByDate(e.getValue())))
                .toList();
        return new ExamPrints.Timetable(letterhead(), exam.getName(), exam.getSession().getName(),
                exam.getStartDate(), exam.getEndDate(), classes);
    }

    /**
     * Admit cards for one section, or for every section of a class, in roll
     * order. Every card carries the class's papers.
     */
    @Transactional(readOnly = true)
    public ExamPrints.AdmitCards admitCards(UUID examId, UUID classId, UUID sectionId) {
        Exam exam = exams.find(examId);
        if (classId == null && sectionId == null) {
            throw new BusinessRuleException("Choose a class or a section");
        }
        AcademicSession session = academics.requireCurrentSession();
        List<Section> chosen = sectionId != null
                ? List.of(academics.findSection(sectionId))
                : sections.findByClassId(academics.findClass(classId).getId());
        if (chosen.isEmpty()) {
            throw new BusinessRuleException("That class has no sections");
        }
        SchoolClass schoolClass = chosen.getFirst().getSchoolClass();

        List<ExamPrints.Paper> papers = sortByDate(schedules.findForExamAndClass(exam.getId(), schoolClass.getId())
                .stream().map(this::paper).toList());
        if (papers.isEmpty()) {
            throw new BusinessRuleException("%s has no papers in %s yet".formatted(schoolClass.getName(), exam.getName()));
        }

        List<ExamPrints.AdmitCard> cards = new ArrayList<>();
        for (Section section : chosen) {
            for (Enrollment e : enrollments.findEnrolledInSection(section.getId(), session.getId())) {
                var student = e.getStudent();
                cards.add(new ExamPrints.AdmitCard(student.getUuid(), student.fullName(), student.getAdmissionNumber(),
                        e.getRollNumber(), schoolClass.getName(), section.getName(), photoPath(student)));
            }
        }
        return new ExamPrints.AdmitCards(letterhead(), exam.getName(), exam.getSession().getName(),
                schoolClass.getName(), papers, cards);
    }

    // =====================================================================
    // Marksheets and tabulation
    // =====================================================================

    /**
     * Marksheets for a section, or for one student in it. Each carries the
     * section's highest mark per subject and attendance from the start of the
     * session to the exam's end. The position is sent only when the school
     * prints it; the setting is enforced here, not just on the page.
     */
    @Transactional(readOnly = true)
    public ExamPrints.Marksheets marksheets(UUID examId, UUID sectionId, UUID studentId) {
        Exam exam = requirePublished(examId);
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();
        ClassResultResponse cls = results.classResults(examId, sectionId);
        boolean showPosition = settingsEntity().isShowPositionOnMarksheet();

        Map<UUID, Enrollment> byStudent = new HashMap<>();
        for (Enrollment e : enrollments.findEnrolledInSection(section.getId(), session.getId())) {
            byStudent.put(e.getStudent().getUuid(), e);
        }

        LocalDate from = session.getStartDate();
        LocalDate to = attendanceEnd(exam, section);
        Attendance register = attendance(from, to);
        // The class teacher's remark (owner, 2026-11-07), printed under the marks.
        Map<UUID, String> remarkFor = remarks.byStudent(exam);

        List<ExamPrints.Marksheet> sheets = new ArrayList<>();
        for (StudentResultResponse r : cls.results()) {
            if (studentId != null && !r.studentId().equals(studentId)) {
                continue;
            }
            Enrollment e = byStudent.get(r.studentId());
            StudentResultResponse shown = showPosition ? r : withoutRanks(r);
            Attendance.Line line = register.of(e);
            sheets.add(new ExamPrints.Marksheet(shown, e == null ? null : e.getRollNumber(),
                    e == null ? null : photoPath(e.getStudent()),
                    line.attended(), line.workingDays(), line.recordedDays(), line.countedFrom(),
                    remarkFor.get(r.studentId())));
        }
        if (studentId != null && sheets.isEmpty()) {
            throw new ResourceNotFoundException("That student is not in this section");
        }
        return new ExamPrints.Marksheets(letterhead(), exam.getName(), session.getName(),
                cls.className(), cls.sectionName(), showPosition, from, to, highest(cls), sheets);
    }

    /** The whole section, in roll order, with the top three. */
    @Transactional(readOnly = true)
    public ExamPrints.Tabulation tabulation(UUID examId, UUID sectionId) {
        Exam exam = requirePublished(examId);
        Section section = academics.findSection(sectionId);
        AcademicSession session = academics.requireCurrentSession();
        ClassResultResponse cls = results.classResults(examId, sectionId);

        List<ExamPrints.SubjectColumn> subjects = schedules
                .findForExamAndClass(exam.getId(), section.getSchoolClass().getId()).stream()
                .map(p -> new ExamPrints.SubjectColumn(p.getSubject().getUuid(), p.getSubject().getName(),
                        p.getMaxMarks().toPlainString()))
                .toList();

        Map<UUID, String> rolls = new HashMap<>();
        for (Enrollment e : enrollments.findEnrolledInSection(section.getId(), session.getId())) {
            if (e.getRollNumber() != null) {
                rolls.put(e.getStudent().getUuid(), e.getRollNumber());
            }
        }

        List<ExamPrints.PositionHolder> top = cls.results().stream()
                .filter(r -> r.sectionRank() != null && r.sectionRank() <= 3)
                .sorted(java.util.Comparator.comparing(StudentResultResponse::sectionRank)
                        .thenComparing(StudentResultResponse::studentName))
                .map(r -> new ExamPrints.PositionHolder(r.sectionRank(), r.studentName(), r.admissionNumber(), r.percentage()))
                .toList();

        return new ExamPrints.Tabulation(letterhead(), exam.getName(), session.getName(), cls.className(),
                cls.sectionName(), subjects, cls.results(), rolls, cls.passedCount(), cls.classAverage(), top);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    Exam requirePublished(UUID examId) {
        Exam exam = exams.find(examId);
        if (!exam.isPublished()) {
            throw new BusinessRuleException(
                    "The results of %s are not published yet, so they cannot be printed".formatted(exam.getName()));
        }
        return exam;
    }

    /**
     * The last day attendance counts to: the exam's end date, else its last
     * paper for the class, else today -- and never after today.
     */
    LocalDate attendanceEnd(Exam exam, Section section) {
        LocalDate end = exam.getEndDate();
        if (end == null) {
            end = schedules.findForExamAndClass(exam.getId(), section.getSchoolClass().getId()).stream()
                    .map(ExamSchedule::getExamDate).filter(java.util.Objects::nonNull)
                    .max(LocalDate::compareTo).orElse(null);
        }
        LocalDate today = clock.today();
        return end == null || end.isAfter(today) ? today : end;
    }

    /** The register from {@code from} to {@code to}, ready to read per student. */
    Attendance attendance(LocalDate from, LocalDate to) {
        Map<Long, BigDecimal> attended = new HashMap<>();
        Map<Long, Integer> recorded = new HashMap<>();
        tally(from, to, attended, recorded);
        return new Attendance(from, workingDates(from, to), attended, recorded);
    }

    /**
     * The register over a span: per student, days attended and days with any
     * mark, against the school's working days.
     */
    record Attendance(LocalDate from, List<LocalDate> workingDates, Map<Long, BigDecimal> attended,
                      Map<Long, Integer> recorded) {

        /** What a marksheet or result card prints for one student. */
        record Line(String attended, int workingDays, int recordedDays, LocalDate countedFrom) {
        }

        Line of(Enrollment e) {
            BigDecimal days = e == null ? BigDecimal.ZERO : attended.getOrDefault(e.getStudent().getId(), BigDecimal.ZERO);
            // Counted from the later of the session's start and the day the
            // child was admitted: a June admission is not short of April.
            LocalDate admitted = e == null ? null : e.getStudent().getAdmissionDate();
            LocalDate countedFrom = admitted != null && admitted.isAfter(from) ? admitted : from;
            long working = workingDates.stream().filter(d -> !d.isBefore(countedFrom)).count();
            return new Line(days.stripTrailingZeros().toPlainString(), (int) working,
                    e == null ? 0 : recorded.getOrDefault(e.getStudent().getId(), 0), countedFrom);
        }
    }

    /**
     * Per student: days attended (present and late count one, a half day
     * half) and days with any mark at all, so a day nobody marked is never
     * read as an absence.
     */
    private void tally(LocalDate from, LocalDate to, Map<Long, BigDecimal> attended, Map<Long, Integer> recorded) {
        if (to.isBefore(from)) {
            return;
        }
        for (Object[] row : attendance.tallyByStudentAndStatusBetween(from, to)) {
            AttendanceStatus status = (AttendanceStatus) row[1];
            long count = ((Number) row[2]).longValue();
            attended.merge((Long) row[0], BigDecimal.valueOf(status.attendanceWeight())
                    .multiply(BigDecimal.valueOf(count)), BigDecimal::add);
            recorded.merge((Long) row[0], (int) count, Integer::sum);
        }
    }

    /** The school's working days in the span, holidays left out. */
    private List<LocalDate> workingDates(LocalDate from, LocalDate to) {
        List<LocalDate> dates = new ArrayList<>();
        if (to.isBefore(from)) {
            return dates;
        }
        AttendanceSettings settings = calendar.settings();
        Set<LocalDate> holidays = calendar.holidayDatesBetween(from, to);
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (settings.isWorkingDay(d.getDayOfWeek()) && !holidays.contains(d)) {
                dates.add(d);
            }
        }
        return dates;
    }

    /** The highest mark in each subject among the section's students who sat it. */
    private static Map<UUID, String> highest(ClassResultResponse cls) {
        Map<UUID, BigDecimal> best = new HashMap<>();
        for (StudentResultResponse r : cls.results()) {
            for (SubjectResultResponse s : r.subjects()) {
                if (s.marksObtained() != null && !s.absent()) {
                    best.merge(s.subjectId(), new BigDecimal(s.marksObtained()), BigDecimal::max);
                }
            }
        }
        Map<UUID, String> out = new LinkedHashMap<>();
        best.forEach((k, v) -> out.put(k, v.toPlainString()));
        return out;
    }

    private static StudentResultResponse withoutRanks(StudentResultResponse r) {
        return new StudentResultResponse(r.studentId(), r.studentName(), r.admissionNumber(), r.className(),
                r.sectionName(), r.examName(), r.subjects(), r.totalMarks(), r.totalMaxMarks(), r.percentage(),
                r.grade(), r.passed(), r.outcome(), r.subjectsPassed(), r.subjectsFailed(), r.subjectsAbsent(),
                null, null, r.sectionSize(), r.published());
    }

    static String photoPath(com.schoolmanagement.people.student.Student student) {
        return com.schoolmanagement.common.storage.ImageUpload.apiPath(
                "/students/" + student.getUuid() + "/photo", student.getPhotoUrl());
    }

    private ExamPrints.Paper paper(ExamSchedule p) {
        return new ExamPrints.Paper(p.getExamDate(),
                p.getExamDate() == null ? null : p.getExamDate().getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH),
                p.getStartTime(), p.getEndTime(), p.getSubject().getName(), p.getRoom(),
                p.getMaxMarks().toPlainString());
    }

    private static List<ExamPrints.Paper> sortByDate(List<ExamPrints.Paper> papers) {
        return papers.stream()
                .sorted(java.util.Comparator.comparing(ExamPrints.Paper::date,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                        .thenComparing(ExamPrints.Paper::startTime,
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                        .thenComparing(ExamPrints.Paper::subjectName))
                .toList();
    }

    Letterhead letterhead() {
        Long schoolId = TenantContext.require();
        return FeePrintService.letterhead(schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId)));
    }
}

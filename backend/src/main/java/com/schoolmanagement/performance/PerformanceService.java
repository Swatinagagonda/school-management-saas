package com.schoolmanagement.performance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.exams.Exam;
import com.schoolmanagement.exams.ExamRepository;
import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Student performance (owner, 2026-12-16), step P2: the whole school by class, for the principal (and an admin the
 * principal allows). Read only; facts only (counts and percentages), never a ranking: classes are listed by their
 * order, not by how they did.
 *
 * <ul>
 *   <li>The current school year, from its first day to today.</li>
 *   <li>Attendance as on the attendance reports: Present and Late count a day, Half day half, Excused on neither side;
 *       "below the minimum" against the school's own minimum, and only for a student with days marked.</li>
 *   <li>Each published exam's class average as on the results page (only published exams count), and each subject's
 *       average in it; a paper marked Absent, or with no mark yet, is left out of that subject, never a zero.</li>
 *   <li>Current Active students only. A branch admin sees only their campus's classes (the campus limit).</li>
 * </ul>
 */
@Service
public class PerformanceService {

    /**
     * One subject of a published exam in one class: the class average in it, from the students with a mark in that
     * paper. A paper marked Absent, or with no mark entered, is left out, never counted as zero.
     */
    public record SubjectAverage(UUID subjectId, String subjectName, String average, int marked, int absent) {
    }

    /** One published exam in one class: the overall class average (as on the results page) and each subject's. */
    public record ExamAverage(UUID examId, String examName, String average, List<SubjectAverage> subjects) {
    }

    public record SectionRow(UUID sectionId, String className, String sectionName, int students, String attendance,
                             int belowMinimum, List<ExamAverage> exams) {
    }

    public record SchoolView(String yearName, LocalDate from, LocalDate to, String minimum, List<SectionRow> sections) {
    }

    private record Section(long id, UUID uuid, long classId, String className, String name) {
    }

    /** A class section someone may open: their own as class teacher, or any for the principal. */
    public record SectionRef(UUID sectionId, String className, String sectionName) {
    }

    /** One subject paper of a published exam in this class. */
    public record PaperHead(UUID subjectId, String subjectName, String maxMarks, String passingMarks) {
    }

    public record ExamHead(UUID examId, String examName, LocalDate startDate, List<PaperHead> papers) {
    }

    /** One student's mark in one paper: the marks, or absent; {@code passed} null when there is no mark. */
    public record Mark(UUID subjectId, String marks, boolean absent, Boolean passed) {
    }

    /** One student's result in one published exam: the overall percentage (as on the results page) and each paper. */
    public record StudentExam(UUID examId, String percentage, boolean complete, List<Mark> marks) {
    }

    public record StudentRow(UUID studentId, String name, String admissionNumber, String attendance,
                             boolean belowMinimum, List<StudentExam> exams) {
    }

    /** A student who needs attention, and why, in plain words: facts only. */
    public record Attention(UUID studentId, String name, List<String> reasons) {
    }

    public record SectionView(UUID sectionId, String className, String sectionName, String yearName, LocalDate from,
                              LocalDate to, String minimum, List<ExamHead> exams, List<StudentRow> students,
                              List<Attention> needsAttention) {
    }

    /** A subject someone teaches in a class this year (step P4). */
    public record SubjectRef(UUID sectionId, String className, String sectionName, UUID subjectId, String subjectName) {
    }

    /** One student's mark in this subject in each published exam that set it. */
    public record SubjectStudent(UUID studentId, String name, String admissionNumber, List<Mark> marks) {
    }

    /** One published exam's paper in this subject, and the class average in it (Absent or no mark left out). */
    public record SubjectExam(UUID examId, String examName, String maxMarks, String passingMarks, String average,
                              int marked, int absent) {
    }

    /** One subject in one class (step P4): nothing about other subjects, and no overall figures. */
    public record SubjectView(UUID sectionId, String className, String sectionName, UUID subjectId, String subjectName,
                              String yearName, List<SubjectExam> exams, List<SubjectStudent> students) {
    }

    /** How far a student's overall percentage must fall between the last two published exams to be noted. */
    static final BigDecimal DROP = new BigDecimal("10");

    private record Days(long studentId, long sectionId, int counted, BigDecimal earned) {
    }

    private final JdbcTemplate jdbc;
    private final AcademicStructureService academics;
    private final AttendanceCalendarService calendar;
    private final ExamRepository exams;
    private final ResultService results;
    private final SchoolClock clock;
    private final CurrentUser currentUser;

    public PerformanceService(JdbcTemplate jdbc, AcademicStructureService academics, AttendanceCalendarService calendar,
                              ExamRepository exams, ResultService results, SchoolClock clock, CurrentUser currentUser) {
        this.jdbc = jdbc;
        this.academics = academics;
        this.calendar = calendar;
        this.exams = exams;
        this.results = results;
        this.clock = clock;
        this.currentUser = currentUser;
    }

    /** The whole school by class: only for the principal, or an admin the principal allows. */
    @Transactional(readOnly = true)
    public SchoolView school() {
        if (!wholeSchool()) {
            throw new AccessDeniedException("The whole school's figures are for the principal and the office.");
        }
        Long schoolId = TenantContext.require();
        AcademicSession year = academics.requireCurrentSession();
        LocalDate from = year.getStartDate();
        LocalDate today = clock.today();
        LocalDate to = today.isBefore(year.getEndDate()) ? today : year.getEndDate();
        BigDecimal minimum = calendar.settings().getMinimumPercentage();

        // Visible sections (a branch admin's own campus only: the campus limit on classes).
        List<Section> sections = jdbc.query("""
                SELECT s.id, s.uuid, c.id AS class_id, c.name AS class_name, s.name
                  FROM sections s JOIN school_classes c ON c.id = s.class_id
                 WHERE s.school_id = ? AND s.deleted_at IS NULL AND c.deleted_at IS NULL
                 ORDER BY c.numeric_level, c.display_order, c.name, s.name""",
                (rs, n) -> new Section(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getLong("class_id"),
                        rs.getString("class_name"), rs.getString("name")), schoolId);

        // Each current Active student's days this year, by the section they are in now.
        Map<Long, List<Days>> bySection = new HashMap<>();
        jdbc.query("""
                SELECT e.section_id, st.id AS student_id,
                       COUNT(a.id) FILTER (WHERE a.status <> 'EXCUSED') AS counted,
                       COALESCE(SUM(CASE a.status WHEN 'PRESENT' THEN 1.0 WHEN 'LATE' THEN 1.0 WHEN 'HALF_DAY' THEN 0.5
                                                  ELSE 0 END), 0) AS earned
                  FROM enrollments e
                  JOIN students st ON st.id = e.student_id AND st.status = 'ACTIVE' AND st.deleted_at IS NULL
                  LEFT JOIN attendance_records a ON a.student_id = st.id AND a.attendance_date BETWEEN ? AND ?
                 WHERE e.school_id = ? AND e.session_id = ? AND e.status = 'ENROLLED'
                 GROUP BY e.section_id, st.id""",
                rs -> {
                    bySection.computeIfAbsent(rs.getLong("section_id"), k -> new ArrayList<>()).add(new Days(
                            rs.getLong("student_id"), rs.getLong("section_id"), rs.getInt("counted"), rs.getBigDecimal("earned")));
                }, Date.valueOf(from), Date.valueOf(to), schoolId, year.getId());

        Map<Long, List<Exam>> published = new HashMap<>();
        List<SectionRow> rows = new ArrayList<>();
        for (Section s : sections) {
            List<Days> days = bySection.getOrDefault(s.id(), List.of());
            int counted = 0;
            BigDecimal earned = BigDecimal.ZERO;
            int below = 0;
            for (Days d : days) {
                counted += d.counted();
                earned = earned.add(d.earned());
                if (d.counted() > 0 && percent(d.earned(), d.counted()).compareTo(minimum) < 0) {
                    below++;
                }
            }
            List<ExamAverage> averages = new ArrayList<>();
            for (Exam exam : published.computeIfAbsent(s.classId(), id -> exams.findPublishedForClass(year.getId(), id))
                    .stream().sorted(java.util.Comparator.comparing(Exam::getStartDate)).toList()) {
                var cls = results.classResults(exam.getUuid(), s.uuid());
                averages.add(new ExamAverage(exam.getUuid(), exam.getName(), cls.classAverage(), subjects(cls.results())));
            }
            rows.add(new SectionRow(s.uuid(), s.className(), s.name(), days.size(),
                    counted == 0 ? null : percent(earned, counted).toPlainString(), below, averages));
        }
        return new SchoolView(year.getName(), from, to, minimum.toPlainString(), rows);
    }

    /** The sections this person may open: every visible one for the principal, else those they are class teacher of. */
    @Transactional(readOnly = true)
    public List<SectionRef> mySections() {
        Long schoolId = TenantContext.require();
        if (wholeSchool()) {
            return jdbc.query("""
                    SELECT s.uuid, c.name AS class_name, s.name FROM sections s JOIN school_classes c ON c.id = s.class_id
                     WHERE s.school_id = ? AND s.deleted_at IS NULL AND c.deleted_at IS NULL
                     ORDER BY c.numeric_level, c.display_order, c.name, s.name""",
                    (rs, n) -> new SectionRef(rs.getObject("uuid", UUID.class), rs.getString("class_name"), rs.getString("name")),
                    schoolId);
        }
        return jdbc.query("""
                SELECT s.uuid, c.name AS class_name, s.name FROM sections s JOIN school_classes c ON c.id = s.class_id
                  JOIN staff t ON t.id = s.class_teacher_id
                 WHERE s.school_id = ? AND s.deleted_at IS NULL AND c.deleted_at IS NULL AND t.user_id = ?
                 ORDER BY c.numeric_level, c.display_order, c.name, s.name""",
                (rs, n) -> new SectionRef(rs.getObject("uuid", UUID.class), rs.getString("class_name"), rs.getString("name")),
                schoolId, currentUser.id());
    }

    /**
     * One class section (step P3): each current Active student's attendance and marks subject by subject in each
     * published exam this year, and who needs attention. For its class teacher, or the principal (and an admin the
     * principal allows); anyone else is refused.
     */
    @Transactional(readOnly = true)
    public SectionView section(UUID sectionId) {
        Long schoolId = TenantContext.require();
        Section s = jdbc.query("""
                SELECT s.id, s.uuid, c.id AS class_id, c.name AS class_name, s.name, t.user_id AS teacher
                  FROM sections s JOIN school_classes c ON c.id = s.class_id
                  LEFT JOIN staff t ON t.id = s.class_teacher_id
                 WHERE s.uuid = ? AND s.school_id = ? AND s.deleted_at IS NULL""",
                (rs, n) -> {
                    Long teacher = (Long) rs.getObject("teacher");
                    if (!wholeSchool() && (teacher == null || !teacher.equals(currentUser.id()))) {
                        throw new AccessDeniedException("This class's figures are for its class teacher and the principal.");
                    }
                    return new Section(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getLong("class_id"),
                            rs.getString("class_name"), rs.getString("name"));
                }, sectionId, schoolId).stream().findFirst()
                .orElseThrow(() -> com.schoolmanagement.common.error.ResourceNotFoundException.of("Class", sectionId));

        AcademicSession year = academics.requireCurrentSession();
        LocalDate from = year.getStartDate();
        LocalDate today = clock.today();
        LocalDate to = today.isBefore(year.getEndDate()) ? today : year.getEndDate();
        BigDecimal minimum = calendar.settings().getMinimumPercentage();

        record Kid(long id, UUID uuid, String name, String number, int counted, BigDecimal earned) {
        }
        List<Kid> kids = jdbc.query("""
                SELECT st.id, st.uuid, st.first_name || ' ' || st.last_name AS name, st.admission_number,
                       COUNT(a.id) FILTER (WHERE a.status <> 'EXCUSED') AS counted,
                       COALESCE(SUM(CASE a.status WHEN 'PRESENT' THEN 1.0 WHEN 'LATE' THEN 1.0 WHEN 'HALF_DAY' THEN 0.5
                                                  ELSE 0 END), 0) AS earned
                  FROM enrollments e
                  JOIN students st ON st.id = e.student_id AND st.status = 'ACTIVE' AND st.deleted_at IS NULL
                  LEFT JOIN attendance_records a ON a.student_id = st.id AND a.attendance_date BETWEEN ? AND ?
                 WHERE e.school_id = ? AND e.session_id = ? AND e.section_id = ? AND e.status = 'ENROLLED'
                 GROUP BY st.id, st.uuid, st.first_name, st.last_name, st.admission_number
                 ORDER BY st.first_name, st.last_name""",
                (rs, n) -> new Kid(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getString("name"),
                        rs.getString("admission_number"), rs.getInt("counted"), rs.getBigDecimal("earned")),
                Date.valueOf(from), Date.valueOf(to), schoolId, year.getId(), s.id());

        // Each published exam of this class, oldest first, and every student's result in it, as on the results page.
        List<Exam> published = exams.findPublishedForClass(year.getId(), s.classId()).stream()
                .sorted(java.util.Comparator.comparing(Exam::getStartDate).thenComparing(Exam::getName)).toList();
        List<ExamHead> heads = new ArrayList<>();
        Map<UUID, Map<UUID, com.schoolmanagement.exams.dto.StudentResultResponse>> byExam = new HashMap<>();
        for (Exam exam : published) {
            var cls = results.classResults(exam.getUuid(), s.uuid());
            Map<UUID, com.schoolmanagement.exams.dto.StudentResultResponse> byStudent = new HashMap<>();
            Map<UUID, PaperHead> papers = new java.util.LinkedHashMap<>();
            for (var r : cls.results()) {
                byStudent.put(r.studentId(), r);
                for (var p : r.subjects()) {
                    papers.putIfAbsent(p.subjectId(), new PaperHead(p.subjectId(), p.subjectName(), p.maxMarks(), p.passingMarks()));
                }
            }
            byExam.put(exam.getUuid(), byStudent);
            heads.add(new ExamHead(exam.getUuid(), exam.getName(), exam.getStartDate(), List.copyOf(papers.values())));
        }

        List<StudentRow> rows = new ArrayList<>();
        List<Attention> attention = new ArrayList<>();
        for (Kid k : kids) {
            String attendance = k.counted() == 0 ? null : percent(k.earned(), k.counted()).toPlainString();
            boolean below = k.counted() > 0 && percent(k.earned(), k.counted()).compareTo(minimum) < 0;
            List<StudentExam> mine = new ArrayList<>();
            for (ExamHead head : heads) {
                var r = byExam.get(head.examId()).get(k.uuid());
                if (r == null) {
                    mine.add(new StudentExam(head.examId(), null, false, List.of()));
                    continue;
                }
                boolean any = r.subjectsPassed() + r.subjectsFailed() > 0;
                mine.add(new StudentExam(head.examId(), any ? r.percentage() : null, r.outcome().ranked(),
                        r.subjects().stream().map(p -> new Mark(p.subjectId(), p.marksObtained(), p.absent(),
                                p.absent() || p.marksObtained() == null ? null : p.passed())).toList()));
            }
            rows.add(new StudentRow(k.uuid(), k.name(), k.number(), attendance, below, mine));

            // Who needs attention, and why: facts only.
            List<String> reasons = new ArrayList<>();
            if (below) {
                reasons.add("Attendance " + attendance + "%, below the minimum of " + minimum.stripTrailingZeros().toPlainString() + "%");
            }
            if (heads.size() >= 2) {
                StudentExam before = mine.get(mine.size() - 2);
                StudentExam after = mine.get(mine.size() - 1);
                if (before.percentage() != null && after.percentage() != null) {
                    BigDecimal fall = new BigDecimal(before.percentage()).subtract(new BigDecimal(after.percentage()));
                    if (fall.compareTo(DROP) >= 0) {
                        reasons.add("Down from " + before.percentage() + "% in " + heads.get(heads.size() - 2).examName()
                                + " to " + after.percentage() + "% in " + heads.get(heads.size() - 1).examName());
                    }
                }
            }
            if (!heads.isEmpty()) {
                ExamHead latest = heads.get(heads.size() - 1);
                for (Mark m : mine.get(mine.size() - 1).marks()) {
                    if (Boolean.FALSE.equals(m.passed())) {
                        String subject = latest.papers().stream().filter(p -> p.subjectId().equals(m.subjectId()))
                                .map(PaperHead::subjectName).findFirst().orElse("a subject");
                        reasons.add("Below the pass mark in " + subject + " in " + latest.examName());
                    }
                }
            }
            if (!reasons.isEmpty()) {
                attention.add(new Attention(k.uuid(), k.name(), reasons));
            }
        }
        return new SectionView(s.uuid(), s.className(), s.name(), year.getName(), from, to, minimum.toPlainString(),
                heads, rows, attention);
    }

    /** The subjects this person teaches this year, class by class (from their teaching assignments). */
    @Transactional(readOnly = true)
    public List<SubjectRef> mySubjects() {
        Long schoolId = TenantContext.require();
        AcademicSession year = academics.requireCurrentSession();
        return jdbc.query("""
                SELECT s.uuid AS section, c.name AS class_name, s.name AS section_name, sub.uuid AS subject, sub.name AS subject_name
                  FROM teacher_assignments ta
                  JOIN staff t ON t.id = ta.staff_id
                  JOIN sections s ON s.id = ta.section_id AND s.deleted_at IS NULL
                  JOIN school_classes c ON c.id = s.class_id AND c.deleted_at IS NULL
                  JOIN subjects sub ON sub.id = ta.subject_id
                 WHERE ta.school_id = ? AND ta.session_id = ? AND t.user_id = ?
                 ORDER BY c.numeric_level, c.display_order, c.name, s.name, sub.name""",
                (rs, n) -> new SubjectRef(rs.getObject("section", UUID.class), rs.getString("class_name"),
                        rs.getString("section_name"), rs.getObject("subject", UUID.class), rs.getString("subject_name")),
                schoolId, year.getId(), currentUser.id());
    }

    /**
     * One subject in one class (step P4): each published exam that set it, the class average in it, and each current
     * Active student's mark. For the teacher who teaches it there this year, or the principal; anyone else is refused.
     */
    @Transactional(readOnly = true)
    public SubjectView subject(UUID sectionId, UUID subjectId) {
        Long schoolId = TenantContext.require();
        AcademicSession year = academics.requireCurrentSession();
        record Head(long sectionId, long classId, String className, String sectionName, String subjectName, boolean teaches) {
        }
        Head h = jdbc.query("""
                SELECT s.id, c.id AS class_id, c.name AS class_name, s.name AS section_name, sub.name AS subject_name,
                       EXISTS (SELECT 1 FROM teacher_assignments ta JOIN staff t ON t.id = ta.staff_id
                                WHERE ta.section_id = s.id AND ta.subject_id = sub.id AND ta.session_id = ?
                                  AND t.user_id = ?) AS teaches
                  FROM sections s JOIN school_classes c ON c.id = s.class_id, subjects sub
                 WHERE s.uuid = ? AND sub.uuid = ? AND s.school_id = ? AND sub.school_id = ? AND s.deleted_at IS NULL""",
                (rs, n) -> new Head(rs.getLong("id"), rs.getLong("class_id"), rs.getString("class_name"),
                        rs.getString("section_name"), rs.getString("subject_name"), rs.getBoolean("teaches")),
                year.getId(), currentUser.id(), sectionId, subjectId, schoolId, schoolId).stream().findFirst()
                .orElseThrow(() -> com.schoolmanagement.common.error.ResourceNotFoundException.of("Class or subject", sectionId));
        if (!h.teaches() && !wholeSchool()) {
            throw new AccessDeniedException("This subject's figures are for the teacher who teaches it here, and the principal.");
        }

        Map<UUID, String> active = new java.util.LinkedHashMap<>();
        Map<UUID, String> numbers = new HashMap<>();
        jdbc.query("""
                SELECT st.uuid, st.first_name || ' ' || st.last_name AS name, st.admission_number
                  FROM enrollments e JOIN students st ON st.id = e.student_id AND st.status = 'ACTIVE' AND st.deleted_at IS NULL
                 WHERE e.school_id = ? AND e.session_id = ? AND e.section_id = ? AND e.status = 'ENROLLED'
                 ORDER BY st.first_name, st.last_name""",
                rs -> {
                    UUID id = rs.getObject("uuid", UUID.class);
                    active.put(id, rs.getString("name"));
                    numbers.put(id, rs.getString("admission_number"));
                }, schoolId, year.getId(), h.sectionId());

        List<SubjectExam> heads = new ArrayList<>();
        Map<UUID, List<Mark>> marks = new HashMap<>();
        List<Exam> published = exams.findPublishedForClass(year.getId(), h.classId()).stream()
                .sorted(java.util.Comparator.comparing(Exam::getStartDate).thenComparing(Exam::getName)).toList();
        for (Exam exam : published) {
            var cls = results.classResults(exam.getUuid(), sectionId);
            var paper = cls.results().stream().flatMap(r -> r.subjects().stream())
                    .filter(p -> p.subjectId().equals(subjectId)).findFirst().orElse(null);
            if (paper == null) {
                continue; // this exam did not set this subject
            }
            SubjectAverage avg = subjects(cls.results()).stream().filter(a -> a.subjectId().equals(subjectId))
                    .findFirst().orElseThrow();
            heads.add(new SubjectExam(exam.getUuid(), exam.getName(), paper.maxMarks(), paper.passingMarks(),
                    avg.average(), avg.marked(), avg.absent()));
            for (var r : cls.results()) {
                if (!active.containsKey(r.studentId())) {
                    continue;
                }
                var p = r.subjects().stream().filter(x -> x.subjectId().equals(subjectId)).findFirst().orElse(null);
                marks.computeIfAbsent(r.studentId(), k -> new ArrayList<>()).add(p == null
                        ? new Mark(subjectId, null, false, null)
                        : new Mark(subjectId, p.marksObtained(), p.absent(),
                                p.absent() || p.marksObtained() == null ? null : p.passed()));
            }
        }
        List<SubjectStudent> students = new ArrayList<>();
        active.forEach((id, name) -> students.add(new SubjectStudent(id, name, numbers.get(id),
                marks.getOrDefault(id, List.of()))));
        return new SubjectView(sectionId, h.className(), h.sectionName(), subjectId, h.subjectName(), year.getName(),
                heads, students);
    }

    /** One place on a class's leaderboard: the rank and percentage exactly as the results page shows them. */
    public record LeaderEntry(int rank, UUID studentId, String name, String admissionNumber, String percentage) {
    }

    /**
     * A class's leaderboard (L1): the top {@value #TOP} of its latest published exam this year, ties sharing a rank.
     * {@code notPlaced}: students with a paper marked Absent, who have no position (never a zero), as on the results page.
     */
    public record ClassBoard(UUID sectionId, String className, String sectionName, UUID examId, String examName,
                             List<LeaderEntry> top, int notPlaced) {
    }

    /** How many places a class's leaderboard shows (owner, 2026-12-17). */
    public static final int TOP = 10;

    /**
     * Step L1 (owner, 2026-12-17): the student leaderboard, for staff only. The principal (and an admin the principal
     * allows) sees every class they can see; a class teacher only their own class; anyone else, nothing. The parent
     * and student portal never call this (they lack performance:read). Ranks come straight from the results page
     * (ResultService), so they always agree: only published exams, ties share a rank, a paper marked Absent means no
     * position rather than a zero.
     */
    @Transactional(readOnly = true)
    public List<ClassBoard> leaderboard() {
        Long schoolId = TenantContext.require();
        AcademicSession year = academics.requireCurrentSession();
        boolean all = wholeSchool();
        List<Section> sections = jdbc.query("""
                SELECT s.id, s.uuid, c.id AS class_id, c.name AS class_name, s.name
                  FROM sections s JOIN school_classes c ON c.id = s.class_id
                  LEFT JOIN staff t ON t.id = s.class_teacher_id
                 WHERE s.school_id = ? AND s.deleted_at IS NULL AND c.deleted_at IS NULL
                   AND (? OR t.user_id = ?)
                 ORDER BY c.numeric_level, c.display_order, c.name, s.name""",
                (rs, n) -> new Section(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getLong("class_id"),
                        rs.getString("class_name"), rs.getString("name")), schoolId, all, currentUser.id());

        Map<Long, java.util.Optional<Exam>> latest = new HashMap<>();
        List<ClassBoard> boards = new ArrayList<>();
        for (Section s : sections) {
            java.util.Optional<Exam> exam = latest.computeIfAbsent(s.classId(), id -> exams.findPublishedForClass(year.getId(), id)
                    .stream().max(java.util.Comparator.comparing(Exam::getStartDate).thenComparing(Exam::getName)));
            if (exam.isEmpty()) {
                boards.add(new ClassBoard(s.uuid(), s.className(), s.name(), null, null, List.of(), 0));
                continue;
            }
            var cls = results.classResults(exam.get().getUuid(), s.uuid());
            List<LeaderEntry> top = cls.results().stream()
                    .filter(r -> r.sectionRank() != null && r.sectionRank() <= TOP)
                    .sorted(java.util.Comparator.comparing(com.schoolmanagement.exams.dto.StudentResultResponse::sectionRank)
                            .thenComparing(com.schoolmanagement.exams.dto.StudentResultResponse::studentName))
                    .map(r -> new LeaderEntry(r.sectionRank(), r.studentId(), r.studentName(), r.admissionNumber(), r.percentage()))
                    .toList();
            int notPlaced = (int) cls.results().stream()
                    .filter(r -> r.outcome() == com.schoolmanagement.exams.ResultOutcome.INCOMPLETE).count();
            boards.add(new ClassBoard(s.uuid(), s.className(), s.name(), exam.get().getUuid(), exam.get().getName(), top, notPlaced));
        }
        return boards;
    }

    private boolean wholeSchool() {
        return currentUser.has("dashboard:principal") || currentUser.has("dashboard:admin");
    }

    /**
     * Each subject's class average in one exam, in the order the papers come: the mean of the students' percentages in
     * that paper, over those with a mark. Absent, or no mark yet, is left out (not a zero).
     */
    static List<SubjectAverage> subjects(List<com.schoolmanagement.exams.dto.StudentResultResponse> students) {
        Map<UUID, String> names = new java.util.LinkedHashMap<>();
        Map<UUID, BigDecimal> sums = new HashMap<>();
        Map<UUID, Integer> marked = new HashMap<>();
        Map<UUID, Integer> absent = new HashMap<>();
        for (var student : students) {
            for (var paper : student.subjects()) {
                names.putIfAbsent(paper.subjectId(), paper.subjectName());
                if (paper.absent()) {
                    absent.merge(paper.subjectId(), 1, Integer::sum);
                } else if (paper.marksObtained() != null && paper.maxMarks() != null
                        && new BigDecimal(paper.maxMarks()).signum() > 0) {
                    BigDecimal pct = new BigDecimal(paper.marksObtained()).multiply(BigDecimal.valueOf(100))
                            .divide(new BigDecimal(paper.maxMarks()), 4, RoundingMode.HALF_UP);
                    sums.merge(paper.subjectId(), pct, BigDecimal::add);
                    marked.merge(paper.subjectId(), 1, Integer::sum);
                }
            }
        }
        List<SubjectAverage> out = new ArrayList<>();
        names.forEach((id, name) -> {
            int n = marked.getOrDefault(id, 0);
            out.add(new SubjectAverage(id, name,
                    n == 0 ? null : sums.get(id).divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP).toPlainString(),
                    n, absent.getOrDefault(id, 0)));
        });
        return out;
    }

    /** The weighted attendance percentage, two places, as on the attendance reports. */
    static BigDecimal percent(BigDecimal earned, int counted) {
        return earned.multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP);
    }
}

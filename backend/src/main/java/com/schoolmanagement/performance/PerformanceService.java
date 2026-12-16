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
        if (!currentUser.has("dashboard:principal") && !currentUser.has("dashboard:admin")) {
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

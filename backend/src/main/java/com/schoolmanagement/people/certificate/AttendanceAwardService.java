package com.schoolmanagement.people.certificate;

import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceSettings;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 100% Attendance, suggested from the real attendance records (owner, 2026-12-15, step C3). Read only: it lists the
 * class's current students with where each stands for the period; nothing is ticked or issued here. The office ticks,
 * reviews and confirms on the Issue screen, and the issue checks again.
 *
 * <ul>
 *   <li>School days: the school's working weekdays in the period, less holidays for this class's campus (or the whole
 *       school), plus any day the register was marked anyway. Never a day after today.</li>
 *   <li>Marked days: the days this class's register was marked in the period.</li>
 *   <li>100%: on every marked day the student is Present or Late. Absent, Half day and Excused break it, and so does a
 *       marked day without the student on the register. At least one marked day is needed.</li>
 *   <li>Joined later (admitted after the period started) and left earlier (a leaving date before it ended) cannot be
 *       ticked for that period.</li>
 *   <li>Moved class: a student on another class's register during the period is shown as "needs review" and cannot be
 *       ticked. The school keeps only the current class, not the dates of a move, so the days the student belonged to
 *       each class cannot be told apart; the office judges such a student by hand.</li>
 *   <li>Only current students (Active, in this class this year) appear; former, transferred and inactive never do.</li>
 * </ul>
 * The section is looked up through its class, so a branch admin cannot see another campus's class (campus limit).
 */
@Service
public class AttendanceAwardService {

    /** Below this share of school days marked, the office is warned that the register has gaps. */
    static final double FEW_MARKED = 0.9;
    /** The longest period looked at, a little over a school year. */
    static final int MAX_DAYS = 400;

    /** Where a student stands for 100% Attendance in the period. Only FULL can be ticked. */
    public enum Standing { FULL, NOT_FULL, JOINED_LATER, LEFT_EARLIER, NEEDS_REVIEW, ALREADY_HAS }

    public record Row(UUID studentId, String studentName, String admissionNumber, Standing standing, int attended,
                      int absent, int halfDays, int excused, int notOnRegister) {
    }

    public record Check(UUID sectionId, String className, LocalDate from, LocalDate to, int schoolDays, int markedDays,
                        boolean fewMarked, List<Row> students) {
    }

    private record Section(long id, UUID uuid, String name, Long campusId) {
    }

    private record Kid(long id, UUID uuid, String name, String admissionNumber, LocalDate admittedOn, LocalDate leftOn) {
    }

    private record Tally(int rows, int attended, int absent, int halfDays, int excused) {
    }

    private record Result(Check check, Map<Long, Standing> byStudent) {
    }

    private final JdbcTemplate jdbc;
    private final AttendanceCalendarService calendar;
    private final StudentCertificateRepository certificates;
    private final SchoolClock clock;

    public AttendanceAwardService(JdbcTemplate jdbc, AttendanceCalendarService calendar,
                                  StudentCertificateRepository certificates, SchoolClock clock) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.certificates = certificates;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Check check(UUID sectionId, LocalDate from, LocalDate to) {
        if (sectionId == null) {
            throw new BusinessRuleException("Choose a class.");
        }
        Section section = jdbc.query("""
                SELECT s.id, s.uuid, c.name || ' – ' || s.name AS name, c.campus_id
                  FROM sections s JOIN school_classes c ON c.id = s.class_id
                 WHERE s.uuid = ? AND s.school_id = ?""",
                (rs, n) -> new Section(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getString("name"),
                        (Long) rs.getObject("campus_id")), sectionId, TenantContext.require())
                .stream().findFirst().orElseThrow(() -> ResourceNotFoundException.of("Class", sectionId));
        return judge(section, from, to).check();
    }

    /**
     * The issue's own check for 100% Attendance: where each student stands in their current class for the period, so a
     * certificate is never issued against the records even if the screen was bypassed. A student not in a class now is
     * left out (and so not FULL).
     */
    @Transactional(readOnly = true)
    public Map<Long, Standing> standings(Collection<Long> studentIds, LocalDate from, LocalDate to) {
        Map<Long, Standing> all = new HashMap<>();
        if (studentIds.isEmpty()) {
            return all;
        }
        Set<Long> wanted = new HashSet<>(studentIds);
        List<Section> sections = jdbc.query("""
                SELECT DISTINCT s.id, s.uuid, c.name || ' – ' || s.name AS name, c.campus_id
                  FROM enrollments e
                  JOIN academic_sessions a ON a.id = e.session_id AND a.is_current
                  JOIN sections s ON s.id = e.section_id
                  JOIN school_classes c ON c.id = s.class_id
                 WHERE e.school_id = ? AND e.status = 'ENROLLED' AND e.student_id = ANY (?)""",
                (rs, n) -> new Section(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getString("name"),
                        (Long) rs.getObject("campus_id")),
                TenantContext.require(), wanted.toArray(Long[]::new));
        for (Section section : sections) {
            judge(section, from, to).byStudent().forEach((id, standing) -> {
                if (wanted.contains(id)) {
                    all.put(id, standing);
                }
            });
        }
        return all;
    }

    private Result judge(Section section, LocalDate from, LocalDate to) {
        LocalDate today = clock.today();
        if (from == null || to == null) {
            throw new BusinessRuleException("Give both dates of the period.");
        }
        if (to.isBefore(from)) {
            throw new BusinessRuleException("The period ends before it starts.");
        }
        if (to.isAfter(today)) {
            throw new BusinessRuleException("The period cannot end after today.");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw new BusinessRuleException("Choose a period of at most " + MAX_DAYS + " days.");
        }
        Long schoolId = TenantContext.require();
        Date dFrom = Date.valueOf(from);
        Date dTo = Date.valueOf(to);

        // The days this class's register was marked.
        Set<LocalDate> marked = new HashSet<>(jdbc.query("""
                SELECT DISTINCT attendance_date FROM attendance_records
                 WHERE school_id = ? AND section_id = ? AND attendance_date BETWEEN ? AND ?""",
                (rs, n) -> rs.getDate(1).toLocalDate(), schoolId, section.id(), dFrom, dTo));

        // School days: working weekdays, less this campus's (or the whole school's) holidays, plus any marked day.
        Set<LocalDate> holidays = new HashSet<>(jdbc.query("""
                SELECT holiday_date FROM holidays
                 WHERE school_id = ? AND holiday_date BETWEEN ? AND ? AND (campus_id IS NULL OR campus_id = ?)""",
                (rs, n) -> rs.getDate(1).toLocalDate(), schoolId, dFrom, dTo, section.campusId()));
        AttendanceSettings settings = calendar.settings();
        Set<LocalDate> schoolDays = new HashSet<>(marked);
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (settings.isWorkingDay(d.getDayOfWeek()) && !holidays.contains(d)) {
                schoolDays.add(d);
            }
        }

        // The class's current students: Active, in this class in the current year. Former and inactive never appear.
        List<Kid> kids = jdbc.query("""
                SELECT st.id, st.uuid, st.first_name || ' ' || st.last_name AS name, st.admission_number,
                       st.admission_date, st.left_on
                  FROM enrollments e
                  JOIN academic_sessions a ON a.id = e.session_id AND a.is_current
                  JOIN students st ON st.id = e.student_id
                 WHERE e.school_id = ? AND e.section_id = ? AND e.status = 'ENROLLED'
                   AND st.status = 'ACTIVE' AND st.deleted_at IS NULL
                 ORDER BY st.first_name, st.last_name""",
                (rs, n) -> new Kid(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getString("name"),
                        rs.getString("admission_number"), rs.getDate("admission_date").toLocalDate(),
                        rs.getDate("left_on") == null ? null : rs.getDate("left_on").toLocalDate()),
                schoolId, section.id());

        Map<Long, Tally> tallies = new HashMap<>();
        jdbc.query("""
                SELECT student_id, COUNT(DISTINCT attendance_date) AS rows,
                       COUNT(DISTINCT attendance_date) FILTER (WHERE status IN ('PRESENT', 'LATE')) AS attended,
                       COUNT(*) FILTER (WHERE status = 'ABSENT') AS absent,
                       COUNT(*) FILTER (WHERE status = 'HALF_DAY') AS half,
                       COUNT(*) FILTER (WHERE status = 'EXCUSED') AS excused
                  FROM attendance_records
                 WHERE school_id = ? AND section_id = ? AND attendance_date BETWEEN ? AND ?
                 GROUP BY student_id""",
                rs -> {
                    tallies.put(rs.getLong("student_id"), new Tally(rs.getInt("rows"), rs.getInt("attended"),
                            rs.getInt("absent"), rs.getInt("half"), rs.getInt("excused")));
                }, schoolId, section.id(), dFrom, dTo);
        Set<Long> movedClass = new HashSet<>(jdbc.query("""
                SELECT DISTINCT student_id FROM attendance_records
                 WHERE school_id = ? AND section_id <> ? AND attendance_date BETWEEN ? AND ?""",
                (rs, n) -> rs.getLong(1), schoolId, section.id(), dFrom, dTo));

        int markedDays = marked.size();
        List<Row> rows = new ArrayList<>();
        Map<Long, Standing> byStudent = new HashMap<>();
        for (Kid k : kids) {
            Tally t = tallies.getOrDefault(k.id(), new Tally(0, 0, 0, 0, 0));
            int notOnRegister = Math.max(0, markedDays - t.rows());
            Standing standing;
            if (k.admittedOn().isAfter(from)) {
                standing = Standing.JOINED_LATER;
            } else if (k.leftOn() != null && k.leftOn().isBefore(to)) {
                standing = Standing.LEFT_EARLIER;
            } else if (movedClass.contains(k.id())) {
                standing = Standing.NEEDS_REVIEW;
            } else if (certificates.alreadyHas(k.id(), CertificateKind.ATTENDANCE_100,
                    CertificateKind.ATTENDANCE_100.title(), true, from, to)) {
                standing = Standing.ALREADY_HAS;
            } else if (markedDays > 0 && t.attended() == markedDays && notOnRegister == 0) {
                standing = Standing.FULL;
            } else {
                standing = Standing.NOT_FULL;
            }
            rows.add(new Row(k.uuid(), k.name(), k.admissionNumber(), standing, t.attended(), t.absent(),
                    t.halfDays(), t.excused(), notOnRegister));
            byStudent.put(k.id(), standing);
        }
        boolean few = markedDays < schoolDays.size() * FEW_MARKED;
        return new Result(new Check(section.uuid(), section.name(), from, to, schoolDays.size(), markedDays, few, rows),
                byStudent);
    }
}

package com.schoolmanagement.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link AttendanceRecord}.
 *
 * <p>Tenant filtering is automatic: no method mentions school_id and none
 * needs to. Hibernate's {@code @TenantId} adds the predicate and a PostgreSQL
 * policy enforces it independently.
 */
public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    Optional<AttendanceRecord> findByUuid(UUID uuid);

    /** Whether a section's register was taken on a day: anyone in it marked. */
    @Query("SELECT COUNT(a) > 0 FROM AttendanceRecord a WHERE a.section.id = :sectionId AND a.attendanceDate = :date")
    boolean registerTaken(@Param("sectionId") Long sectionId, @Param("date") LocalDate date);

    /**
     * Existing marks for a set of students on one date.
     *
     * <p>The heart of idempotent marking: the service loads whatever is
     * already there for the whole submission in ONE query, then updates or
     * inserts per student. Asking per student would be 40 queries for a
     * 40-child register.
     *
     * <p>Keyed by student and date rather than section, matching
     * {@code uq_attendance_student_date} -- a student transferred mid-day
     * still has exactly one row, and this finds it whichever section it was
     * written under.
     */
    @Query("SELECT a FROM AttendanceRecord a "
            + "WHERE a.student.id IN :studentIds AND a.attendanceDate = :date")
    List<AttendanceRecord> findForStudentsOn(@Param("studentIds") Collection<Long> studentIds,
                                             @Param("date") LocalDate date);

    /**
     * A section's register across a date range: the monthly grid (ATT-6).
     *
     * <p>Returned flat and pivoted in the service. Pivoting in SQL would need
     * a column per day of the month, which changes shape with the month.
     */
    @Query("SELECT a FROM AttendanceRecord a JOIN FETCH a.student "
            + "WHERE a.section.id = :sectionId "
            + "AND a.attendanceDate BETWEEN :from AND :to "
            + "ORDER BY a.student.firstName, a.attendanceDate")
    List<AttendanceRecord> findBySectionBetween(@Param("sectionId") Long sectionId,
                                                @Param("from") LocalDate from,
                                                @Param("to") LocalDate to);

    /** One student's history over a range (ATT-7). */
    @Query("SELECT a FROM AttendanceRecord a "
            + "WHERE a.student.id = :studentId "
            + "AND a.attendanceDate BETWEEN :from AND :to "
            + "ORDER BY a.attendanceDate DESC")
    List<AttendanceRecord> findByStudentBetween(@Param("studentId") Long studentId,
                                                @Param("from") LocalDate from,
                                                @Param("to") LocalDate to);

    /**
     * How many marks each section has on a date, as (sectionId, count) pairs.
     *
     * <p>One grouped query for the whole school. The obvious alternative --
     * asking per section -- is an N+1 on a screen whose entire purpose is to
     * list every section at once.
     */
    @Query("SELECT a.section.id, COUNT(a) FROM AttendanceRecord a "
            + "WHERE a.attendanceDate = :date GROUP BY a.section.id")
    List<Object[]> countBySectionOn(@Param("date") LocalDate date);

    /** As {@link #countBySectionOn}, split by status: section id, status, count. */
    @Query("SELECT a.section.id, a.status, COUNT(a) FROM AttendanceRecord a "
            + "WHERE a.attendanceDate = :date GROUP BY a.section.id, a.status")
    List<Object[]> countBySectionAndStatusOn(@Param("date") LocalDate date);

    /**
     * Attendance tallied per student and status over a range: the summary
     * report's one aggregate query (DSH-7).
     *
     * <p>Counted per status rather than reduced to a percentage in SQL,
     * deliberately. The rules for what a day is worth and whether it counts at
     * all live in {@link com.schoolmanagement.attendance.AttendanceStatus} --
     * a half day is 0.5, an excused absence is excluded from both sides of the
     * fraction. Recomputing that in a CASE expression would be a second copy
     * of a policy that has already been decided once, and the report would
     * quietly disagree with the register screen the day either changed.
     *
     * <p>The result is bounded by students times statuses, not by days, so a
     * full-year summary is the same size as a one-week one.
     */
    @Query("SELECT a.student.id, a.status, COUNT(a) FROM AttendanceRecord a "
            + "WHERE a.attendanceDate BETWEEN :from AND :to "
            + "GROUP BY a.student.id, a.status")
    List<Object[]> tallyByStudentAndStatusBetween(@Param("from") LocalDate from,
                                                  @Param("to") LocalDate to);
}

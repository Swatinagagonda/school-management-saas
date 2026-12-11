package com.schoolmanagement.attendance.staff;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StaffAttendanceRepository extends JpaRepository<StaffAttendance, Long> {

    Optional<StaffAttendance> findByStaffIdAndAttendanceDate(Long staffId, LocalDate date);

    /** A member of staff's days carrying a remark, in order: the "Principal away" days (owner, 2026-12-07). */
    List<StaffAttendance> findByStaffIdAndRemarksAndAttendanceDateBetweenOrderByAttendanceDate(
            Long staffId, String remarks, LocalDate from, LocalDate to);

    List<StaffAttendance> findByAttendanceDate(LocalDate date);

    /** A month of the register at once, for working out salaries. */
    @Query("SELECT a FROM StaffAttendance a WHERE a.attendanceDate BETWEEN :from AND :to")
    List<StaffAttendance> findBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** How many were at school on a day: the scan screen's running count. */
    @Query("SELECT COUNT(a) FROM StaffAttendance a WHERE a.attendanceDate = :date "
            + "AND a.status IN (com.schoolmanagement.attendance.staff.StaffAttendanceStatus.PRESENT, "
            + "com.schoolmanagement.attendance.staff.StaffAttendanceStatus.LATE, "
            + "com.schoolmanagement.attendance.staff.StaffAttendanceStatus.HALF_DAY)")
    long countAtSchool(@Param("date") LocalDate date);
}

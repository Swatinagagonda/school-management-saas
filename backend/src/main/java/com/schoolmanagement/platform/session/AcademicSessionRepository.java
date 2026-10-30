package com.schoolmanagement.platform.session;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-filtered automatically; see {@code CampusRepository} for why. */
public interface AcademicSessionRepository extends JpaRepository<AcademicSession, Long> {

    Optional<AcademicSession> findByUuid(UUID uuid);

    Optional<AcademicSession> findByCurrentTrue();

    List<AcademicSession> findAllByOrderByStartDateDesc();

    Optional<AcademicSession> findByName(String name);

    /**
     * The first and last days a student register was marked in this session,
     * so its dates are never moved past them. Asked in JPQL so this module
     * needs nothing from attendance.
     */
    @Query("SELECT MIN(a.attendanceDate) FROM AttendanceRecord a WHERE a.session.id = :sessionId")
    LocalDate firstMarkedDay(@Param("sessionId") Long sessionId);

    @Query("SELECT MAX(a.attendanceDate) FROM AttendanceRecord a WHERE a.session.id = :sessionId")
    LocalDate lastMarkedDay(@Param("sessionId") Long sessionId);
}

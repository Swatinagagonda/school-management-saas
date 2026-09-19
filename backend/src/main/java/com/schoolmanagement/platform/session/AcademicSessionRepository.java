package com.schoolmanagement.platform.session;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-filtered automatically; see {@code CampusRepository} for why. */
public interface AcademicSessionRepository extends JpaRepository<AcademicSession, Long> {

    Optional<AcademicSession> findByUuid(UUID uuid);

    Optional<AcademicSession> findByCurrentTrue();

    List<AcademicSession> findAllByOrderByStartDateDesc();

    Optional<AcademicSession> findByName(String name);
}

package com.schoolmanagement.exams;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ExamSettingsRepository extends JpaRepository<ExamSettings, Long> {

    /** The current school's settings; tenant-filtered, so there is at most one. */
    Optional<ExamSettings> findFirstByOrderByIdAsc();
}

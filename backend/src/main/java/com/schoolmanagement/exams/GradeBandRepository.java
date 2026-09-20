package com.schoolmanagement.exams;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GradeBandRepository extends JpaRepository<GradeBand, Long> {

    Optional<GradeBand> findByUuid(UUID uuid);

    /**
     * Bands from the top down.
     *
     * <p>Descending so the first match wins when resolving a percentage,
     * which makes the lookup a simple scan of a handful of rows rather than a
     * range query.
     */
    List<GradeBand> findAllByOrderByMinPercentageDesc();

    Optional<GradeBand> findByGrade(String grade);
}

package com.schoolmanagement.ai;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;

/** The current school's AI log (the tenant filter picks the school). */
public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {

    long countByUsedOnBetweenAndOutcomeIn(LocalDate from, LocalDate to, Collection<AiUsage.Outcome> outcomes);

    Page<AiUsage> findAllByOrderByIdDesc(Pageable pageable);
}

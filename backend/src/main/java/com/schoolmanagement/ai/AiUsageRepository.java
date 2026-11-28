package com.schoolmanagement.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Its lookups open their own read transaction, so row-level security sees the current school outside a service transaction. */
public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {

    @Transactional(readOnly = true)
    long countByUsedOnBetweenAndOutcomeIn(LocalDate from, LocalDate to, Collection<AiUsage.Outcome> outcomes);

    /** This month's requests per portal and outcome, for Settings › AI: [portal, outcome, count]. */
    @Transactional(readOnly = true)
    @Query("select u.portal, u.outcome, count(u) from AiUsage u where u.usedOn between :from and :to "
            + "group by u.portal, u.outcome")
    List<Object[]> countByPortal(LocalDate from, LocalDate to);
}

package com.schoolmanagement.people.hiring;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.schoolmanagement.people.staff.Staff;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant- and campus-limited by the database (V82). */
public interface CandidateRepository extends JpaRepository<Candidate, Long> {

    Optional<Candidate> findByUuid(UUID uuid);

    /** The candidate a staff member joined from, if they came through hiring. */
    Optional<Candidate> findByStaff(Staff staff);

    /** The candidate, locked until the transaction ends: two people joining the same candidate wait for each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Candidate c WHERE c.uuid = :uuid")
    Optional<Candidate> findByUuidForUpdate(@Param("uuid") UUID uuid);

    /**
     * Candidates by name, phone or post, in these stages, newest first. Every filter is always given (the service
     * fills in "anything"), so no value is ever empty.
     */
    @Query("""
            SELECT c FROM Candidate c
             WHERE c.stage IN :stages
               AND c.source IN :sources
               AND (LOWER(CONCAT(c.firstName, ' ', c.lastName)) LIKE :text
                    OR c.phone LIKE :text OR LOWER(c.appliedFor) LIKE :text)
             ORDER BY c.appliedOn DESC, c.id DESC
            """)
    Page<Candidate> search(@Param("text") String text, @Param("stages") Collection<HiringStage> stages,
                           @Param("sources") Collection<CandidateSource> sources, Pageable pageable);

    /** How many came through the apply link (A3). */
    long countBySource(CandidateSource source);

    @Query("SELECT c.stage, COUNT(c) FROM Candidate c GROUP BY c.stage")
    List<Object[]> countByStage();

    /** Rejected or Withdrawn on or before this day: due for removal. */
    @Query("SELECT c FROM Candidate c WHERE c.stage IN :stages AND c.stageOn <= :before")
    List<Candidate> dueForRemoval(@Param("stages") Collection<HiringStage> stages, @Param("before") LocalDate before);

    /**
     * Open applications (Applied, Shortlisted, Interview) with no activity since {@code before}: neither the candidate
     * nor any of their rounds changed. Never those kept on file at their wish, and never one with a letter.
     */
    @Query(value = """
            SELECT c.* FROM hiring_candidates c
             WHERE c.stage IN ('APPLIED', 'SHORTLISTED', 'INTERVIEW')
               AND NOT c.keep_on_file
               AND NOT EXISTS (SELECT 1 FROM hiring_letters l WHERE l.candidate_id = c.id)
               AND GREATEST(c.updated_at,
                            COALESCE((SELECT MAX(r.updated_at) FROM hiring_rounds r WHERE r.candidate_id = c.id), c.updated_at))
                   < :before
            """, nativeQuery = true)
    List<Candidate> staleOpen(@Param("before") java.time.Instant before);
}

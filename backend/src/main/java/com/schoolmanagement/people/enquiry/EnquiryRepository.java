package com.schoolmanagement.people.enquiry;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnquiryRepository extends JpaRepository<Enquiry, Long>, JpaSpecificationExecutor<Enquiry> {

    Optional<Enquiry> findByUuid(UUID uuid);

    /** The list: each row's class and student come with it, not one query per row. */
    @Override
    @EntityGraph(attributePaths = {"schoolClass", "student"})
    Page<Enquiry> findAll(Specification<Enquiry> spec, Pageable pageable);

    /**
     * Locked until the caller's transaction ends: two clerks pressing Admit on
     * the same enquiry are served one after the other, and the second finds
     * it already admitted.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM Enquiry e WHERE e.uuid = :uuid")
    Optional<Enquiry> findByUuidForUpdate(UUID uuid);

    /** How many enquiries are in each status, for the tabs. */
    @Query("SELECT e.status, COUNT(e) FROM Enquiry e GROUP BY e.status")
    List<Object[]> countByStatus();
}

package com.schoolmanagement.people.staff;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link Staff}.
 *
 * <p>Tenant filtering is automatic: no method mentions school_id and none
 * needs to. Hibernate's {@code @TenantId} adds the predicate and a PostgreSQL
 * policy enforces it independently.
 */
public interface StaffRepository
        extends JpaRepository<Staff, Long>, JpaSpecificationExecutor<Staff> {

    Optional<Staff> findByUuid(UUID uuid);

    Optional<Staff> findByEmployeeNumber(String employeeNumber);

    Optional<Staff> findByUserId(Long userId);

    /** The holder of a check-in card; tenant-filtered, so another school's card is not found. */
    Optional<Staff> findByCheckinToken(String checkinToken);

    /** Everyone still working here, alphabetically: the staff register. */
    List<Staff> findAllByStatusAndDeletedAtIsNullOrderByFirstNameAscLastNameAsc(StaffStatus status);

    /**
     * Paged search with the campus fetched in the same query.
     *
     * <p>Without the entity graph, rendering the campus name on a page of 20
     * staff costs 20 extra queries.
     */
    @Override
    @EntityGraph(attributePaths = "campus")
    Page<Staff> findAll(Specification<Staff> specification, Pageable pageable);

    /**
     * Teachers available for assignment.
     *
     * <p>Used by the academics module in Phase 8 to populate class-teacher
     * and subject-teacher pickers.
     */
    List<Staff> findAllByStaffTypeAndStatusAndDeletedAtIsNullOrderByFirstNameAsc(
            StaffType staffType, StaffStatus status);

    long countByStatusAndDeletedAtIsNull(StaffStatus status);

    /** Active staff per gender, for the dashboard. */
    @Query("SELECT s.gender, COUNT(s) FROM Staff s WHERE s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.staff.StaffStatus.ACTIVE GROUP BY s.gender")
    List<Object[]> countActiveByGender();

    long countByStaffTypeAndStatusAndDeletedAtIsNull(StaffType staffType, StaffStatus status);

    /** Everyone with a stored photo, for the one-off metadata clean-up. */
    List<Staff> findAllByPhotoUrlIsNotNull();
}

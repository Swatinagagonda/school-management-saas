package com.schoolmanagement.finance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeeStructureRepository extends JpaRepository<FeeStructure, Long> {

    Optional<FeeStructure> findByUuid(UUID uuid);

    @Query("SELECT s FROM FeeStructure s JOIN FETCH s.schoolClass "
            + "WHERE s.session.id = :sessionId ORDER BY s.schoolClass.displayOrder")
    List<FeeStructure> findBySession(@Param("sessionId") Long sessionId);

    /**
     * The structures that could apply to a class, narrowest first.
     *
     * <p>A campus-specific structure outranks the school-wide one, which is
     * exactly what a school means when it charges a different amount at one
     * campus. The service takes the first result.
     */
    @Query("SELECT s FROM FeeStructure s "
            + "WHERE s.session.id = :sessionId AND s.schoolClass.id = :classId "
            + "AND s.active = true "
            + "AND (s.campus IS NULL OR s.campus.id = :campusId) "
            + "ORDER BY CASE WHEN s.campus IS NULL THEN 1 ELSE 0 END")
    List<FeeStructure> findApplicable(@Param("sessionId") Long sessionId,
                                      @Param("classId") Long classId,
                                      @Param("campusId") Long campusId);

    /** Structures for a class when the student has no campus set. */
    @Query("SELECT s FROM FeeStructure s "
            + "WHERE s.session.id = :sessionId AND s.schoolClass.id = :classId "
            + "AND s.active = true AND s.campus IS NULL")
    List<FeeStructure> findSchoolWide(@Param("sessionId") Long sessionId,
                                      @Param("classId") Long classId);

    /** Items for a set of structures, fetched in one query for bulk generation. */
    @Query("SELECT i FROM FeeStructureItem i JOIN FETCH i.feeHead "
            + "WHERE i.feeStructure.id IN :structureIds ORDER BY i.feeHead.displayOrder")
    List<FeeStructureItem> findItemsForStructures(
            @Param("structureIds") java.util.Collection<Long> structureIds);
}

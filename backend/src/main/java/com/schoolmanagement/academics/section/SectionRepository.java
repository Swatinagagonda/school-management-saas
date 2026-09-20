package com.schoolmanagement.academics.section;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SectionRepository extends JpaRepository<Section, Long> {

    Optional<Section> findByUuid(UUID uuid);

    /**
     * Sections of one class, with the class fetched in the same query.
     *
     * <p>Section.schoolClass is EAGER, so without the explicit fetch this
     * would issue one extra query per section.
     */
    @Query("SELECT s FROM Section s JOIN FETCH s.schoolClass "
            + "WHERE s.schoolClass.id = :classId AND s.deletedAt IS NULL "
            + "ORDER BY s.name")
    List<Section> findByClassId(@Param("classId") Long classId);

    @Query("SELECT s FROM Section s JOIN FETCH s.schoolClass "
            + "WHERE s.deletedAt IS NULL ORDER BY s.schoolClass.displayOrder, s.name")
    List<Section> findAllActive();

    @Query("SELECT s FROM Section s WHERE s.schoolClass.id = :classId "
            + "AND LOWER(s.name) = LOWER(:name) AND s.deletedAt IS NULL")
    Optional<Section> findByClassAndName(@Param("classId") Long classId, @Param("name") String name);

    List<Section> findAllByClassTeacherIdAndDeletedAtIsNull(Long classTeacherId);

    long countByDeletedAtIsNull();
}

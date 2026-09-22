package com.schoolmanagement.timetable;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link TimetableEntry}.
 *
 * <p>Both grid queries fetch everything the grid renders in one statement.
 * A week is up to seven days by a dozen periods, and lazily loading the
 * subject and teacher per cell would turn one screen into eighty queries.
 */
public interface TimetableEntryRepository extends JpaRepository<TimetableEntry, Long> {

    Optional<TimetableEntry> findByUuid(UUID uuid);

    /** TTB-4, section view. */
    @Query("SELECT e FROM TimetableEntry e "
            + "JOIN FETCH e.periodSlot "
            + "JOIN FETCH e.subject "
            + "LEFT JOIN FETCH e.staff "
            + "WHERE e.section.id = :sectionId AND e.session.id = :sessionId "
            + "ORDER BY e.dayOfWeek ASC, e.periodSlot.startTime ASC")
    List<TimetableEntry> findForSection(@Param("sectionId") Long sectionId,
                                        @Param("sessionId") Long sessionId);

    /** TTB-4, teacher view. Needs the section as well, since it spans classes. */
    @Query("SELECT e FROM TimetableEntry e "
            + "JOIN FETCH e.periodSlot "
            + "JOIN FETCH e.subject "
            + "JOIN FETCH e.section s "
            + "JOIN FETCH s.schoolClass "
            + "WHERE e.staff.id = :staffId AND e.session.id = :sessionId "
            + "ORDER BY e.dayOfWeek ASC, e.periodSlot.startTime ASC")
    List<TimetableEntry> findForStaff(@Param("staffId") Long staffId,
                                      @Param("sessionId") Long sessionId);

    /**
     * The entry already occupying a teacher's slot, if any.
     *
     * <p>Used only to turn a {@code uq_teacher_slot} violation into a message
     * that names the clash. It is NOT the double-booking check -- reading
     * before writing cannot see another transaction's uncommitted row, which
     * is exactly why the rule lives in the index.
     */
    @Query("SELECT e FROM TimetableEntry e "
            + "JOIN FETCH e.section s JOIN FETCH s.schoolClass "
            + "JOIN FETCH e.periodSlot "
            + "WHERE e.staff.id = :staffId AND e.session.id = :sessionId "
            + "AND e.dayOfWeek = :dayOfWeek AND e.periodSlot.id = :slotId")
    Optional<TimetableEntry> findTeacherClash(@Param("staffId") Long staffId,
                                              @Param("sessionId") Long sessionId,
                                              @Param("dayOfWeek") short dayOfWeek,
                                              @Param("slotId") Long slotId);

    long countByPeriodSlotId(Long periodSlotId);

    long countBySessionId(Long sessionId);
}

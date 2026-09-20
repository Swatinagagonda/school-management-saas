package com.schoolmanagement.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {

    Optional<Holiday> findByUuid(UUID uuid);

    List<Holiday> findAllByHolidayDateBetweenOrderByHolidayDateAsc(LocalDate from, LocalDate to);

    /**
     * Holidays in force on a date for a campus.
     *
     * <p>Matches school-wide holidays (null campus) as well as ones declared
     * for this campus specifically. A student's campus closing counts; another
     * campus closing does not.
     */
    @Query("SELECT h FROM Holiday h WHERE h.holidayDate = :date "
            + "AND (h.campus IS NULL OR h.campus.id = :campusId)")
    List<Holiday> findOnDateForCampus(@Param("date") LocalDate date,
                                      @Param("campusId") Long campusId);

    /** School-wide holidays only, for a date with no campus in play. */
    @Query("SELECT h FROM Holiday h WHERE h.holidayDate = :date AND h.campus IS NULL")
    List<Holiday> findSchoolWideOnDate(@Param("date") LocalDate date);

    boolean existsByHolidayDateAndCampusIsNull(LocalDate date);
}

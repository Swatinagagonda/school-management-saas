package com.schoolmanagement.payroll;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SalarySlipRepository extends JpaRepository<SalarySlip, Long> {

    @Query("SELECT s FROM SalarySlip s LEFT JOIN FETCH s.lines WHERE s.uuid = :uuid")
    Optional<SalarySlip> findByUuidWithLines(@Param("uuid") UUID uuid);

    /** A month's slips, cancelled ones included, in the order people appear on the register. */
    @Query("SELECT s FROM SalarySlip s JOIN FETCH s.staff st LEFT JOIN FETCH s.lines "
            + "WHERE s.payPeriod = :period ORDER BY st.firstName, st.lastName, s.id")
    List<SalarySlip> findForPeriod(@Param("period") String period);

    /** The slip that is not cancelled, if any: there is at most one ({@code uq_salary_slips_live}). */
    @Query("SELECT s FROM SalarySlip s LEFT JOIN FETCH s.lines WHERE s.staff.id = :staffId "
            + "AND s.payPeriod = :period "
            + "AND s.status <> com.schoolmanagement.payroll.SalarySlipStatus.CANCELLED")
    Optional<SalarySlip> findLive(@Param("staffId") Long staffId, @Param("period") String period);

    /** One person's issued and paid slips, newest month first (2026-11-18: My salary slips). */
    @Query("SELECT s FROM SalarySlip s WHERE s.staff.id = :staffId "
            + "AND s.status IN (com.schoolmanagement.payroll.SalarySlipStatus.ISSUED, com.schoolmanagement.payroll.SalarySlipStatus.PAID) "
            + "ORDER BY s.payPeriod DESC, s.id DESC")
    List<SalarySlip> findIssuedForStaff(@Param("staffId") Long staffId);
}

package com.schoolmanagement.payroll;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StaffLoanSkipRepository extends JpaRepository<StaffLoanSkip, Long> {

    boolean existsByLoanIdAndPayPeriod(Long loanId, String payPeriod);

    Optional<StaffLoanSkip> findByLoanIdAndPayPeriod(Long loanId, String payPeriod);

    List<StaffLoanSkip> findByLoanIdOrderByPayPeriod(Long loanId);

    /** A person's loans skipped in a month, for showing on their slip. */
    @Query("SELECT s FROM StaffLoanSkip s JOIN FETCH s.loan l WHERE l.staff.id = :staffId "
            + "AND s.payPeriod = :period ORDER BY l.id")
    List<StaffLoanSkip> findForStaffAndPeriod(@Param("staffId") Long staffId, @Param("period") String period);
}

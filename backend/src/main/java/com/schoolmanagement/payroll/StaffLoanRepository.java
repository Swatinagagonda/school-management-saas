package com.schoolmanagement.payroll;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StaffLoanRepository extends JpaRepository<StaffLoan, Long> {

    Optional<StaffLoan> findByUuid(UUID uuid);

    /** Newest first. */
    @Query("SELECT l FROM StaffLoan l WHERE l.status IN :statuses ORDER BY l.id DESC")
    List<StaffLoan> findByStatuses(@Param("statuses") Collection<StaffLoanStatus> statuses);

    /** A person's loans being repaid, oldest first: the order salary repays them in. */
    @Query("SELECT l FROM StaffLoan l WHERE l.staff.id = :staffId "
            + "AND l.status = com.schoolmanagement.payroll.StaffLoanStatus.APPROVED "
            + "ORDER BY l.approvedAt, l.id")
    List<StaffLoan> findBeingRepaid(@Param("staffId") Long staffId);
}

package com.schoolmanagement.finance.online;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Tenant-filtered. */
public interface PaymentLinkAttemptRepository extends JpaRepository<PaymentLinkAttempt, Long> {

    Optional<PaymentLinkAttempt> findByGatewayLinkId(String gatewayLinkId);

    @Query("SELECT a FROM PaymentLinkAttempt a WHERE a.invoice.id = :invoiceId "
            + "AND a.status = com.schoolmanagement.finance.online.PaymentLinkAttempt.Status.OPEN ORDER BY a.id DESC")
    List<PaymentLinkAttempt> findOpenForInvoice(@Param("invoiceId") Long invoiceId);

    /** Opened but not confirmed, created before {@code before}: for the gateway to be asked about. */
    @Query("SELECT a FROM PaymentLinkAttempt a JOIN FETCH a.invoice "
            + "WHERE a.status = com.schoolmanagement.finance.online.PaymentLinkAttempt.Status.OPEN "
            + "AND a.createdAt < :before AND a.createdAt > :since")
    List<PaymentLinkAttempt> findUnconfirmed(@Param("before") Instant before, @Param("since") Instant since);
}

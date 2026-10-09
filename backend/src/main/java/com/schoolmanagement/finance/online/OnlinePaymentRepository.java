package com.schoolmanagement.finance.online;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-filtered. */
public interface OnlinePaymentRepository extends JpaRepository<OnlinePayment, Long> {

    boolean existsByGatewayAndGatewayPaymentId(String gateway, String gatewayPaymentId);

    /**
     * Waits until no other transaction is handling this school's gateway
     * payment, and holds it until this transaction ends. Two deliveries of
     * one payment at the same moment (the gateway retries) are then handled
     * one after the other: the second finds the first's record and is a
     * duplicate, instead of failing on the unique key. A hash collision only
     * makes two unrelated payments wait for each other.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended("
            + "'online_payment:' || :gateway || ':' || :paymentId, :schoolId))) held", nativeQuery = true)
    Integer lockGatewayPayment(@Param("schoolId") long schoolId, @Param("gateway") String gateway,
                               @Param("paymentId") String paymentId);

    Optional<OnlinePayment> findByUuid(UUID uuid);

    @Query("SELECT p FROM OnlinePayment p WHERE (:status IS NULL OR p.status = :status) ORDER BY p.createdAt DESC, p.id DESC")
    Page<OnlinePayment> search(@Param("status") OnlinePayment.Status status, Pageable page);

    /** This invoice's online payments, newest first: what the pay page reports back. */
    List<OnlinePayment> findByInvoiceIdOrderByIdDesc(Long invoiceId);

    long countByStatus(OnlinePayment.Status status);
}

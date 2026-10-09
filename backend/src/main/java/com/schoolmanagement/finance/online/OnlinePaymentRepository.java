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

    Optional<OnlinePayment> findByUuid(UUID uuid);

    @Query("SELECT p FROM OnlinePayment p WHERE (:status IS NULL OR p.status = :status) ORDER BY p.createdAt DESC, p.id DESC")
    Page<OnlinePayment> search(@Param("status") OnlinePayment.Status status, Pageable page);

    /** This invoice's online payments, newest first: what the pay page reports back. */
    List<OnlinePayment> findByInvoiceIdOrderByIdDesc(Long invoiceId);

    long countByStatus(OnlinePayment.Status status);
}

package com.schoolmanagement.finance.online;

import com.schoolmanagement.finance.Invoice;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One gateway payment link we created: for which invoice, and for exactly how
 * many paise. A payment the gateway reports is checked against this.
 */
@Entity
@Table(name = "payment_link_attempts")
public class PaymentLinkAttempt extends TenantAware {

    public enum Status { OPEN, PAID, EXPIRED, CANCELLED }

    @Column(name = "uuid", nullable = false, updatable = false, unique = true)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @Column(name = "gateway", nullable = false, updatable = false, length = 20)
    private String gateway;

    @Column(name = "gateway_link_id", nullable = false, updatable = false, length = 60)
    private String gatewayLinkId;

    @Column(name = "short_url", nullable = false, updatable = false, length = 300)
    private String shortUrl;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private Status status = Status.OPEN;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    protected PaymentLinkAttempt() {
        // Required by JPA.
    }

    public PaymentLinkAttempt(Invoice invoice, String gateway, String gatewayLinkId, String shortUrl,
                              long amountPaise, Instant expiresAt) {
        this.invoice = invoice;
        this.gateway = gateway;
        this.gatewayLinkId = gatewayLinkId;
        this.shortUrl = shortUrl;
        this.amountPaise = amountPaise;
        this.expiresAt = expiresAt;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public String getGateway() {
        return gateway;
    }

    public String getGatewayLinkId() {
        return gatewayLinkId;
    }

    public String getShortUrl() {
        return shortUrl;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}

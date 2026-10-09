package com.schoolmanagement.finance.online;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A payment the gateway reported, once each: recorded as a receipt, or kept
 * as Refund due with the reason (owner decision: money that reached the
 * school is never ignored). Never deleted; the database refuses it.
 */
@Entity
@Table(name = "online_payments")
public class OnlinePayment extends TenantAware {

    public enum Status { RECORDED, REFUND_DUE, REFUNDED }

    /** How we know the money was taken: never the browser. */
    public enum ConfirmedBy { WEBHOOK, GATEWAY_API }

    @Column(name = "uuid", nullable = false, updatable = false, unique = true)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "gateway", nullable = false, updatable = false, length = 20)
    private String gateway;

    @Column(name = "gateway_payment_id", nullable = false, updatable = false, length = 60)
    private String gatewayPaymentId;

    @Column(name = "gateway_link_id", updatable = false, length = 60)
    private String gatewayLinkId;

    @Enumerated(EnumType.STRING)
    @Column(name = "confirmed_by", nullable = false, updatable = false, length = 20)
    private ConfirmedBy confirmedBy;

    @Column(name = "invoice_id", updatable = false)
    private Long invoiceId;

    @Column(name = "student_id", updatable = false)
    private Long studentId;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "method", updatable = false, length = 20)
    private String method;

    @Column(name = "paid_at", nullable = false, updatable = false)
    private Instant paidAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private Status status;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "payment_id")
    private Long paymentId;

    @Column(name = "refund_note", length = 500)
    private String refundNote;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @Column(name = "refunded_by")
    private Long refundedBy;

    protected OnlinePayment() {
        // Required by JPA.
    }

    public OnlinePayment(String gateway, GatewayPayment reported, ConfirmedBy confirmedBy, Long invoiceId,
                         Long studentId) {
        this.gateway = gateway;
        this.gatewayPaymentId = reported.paymentId();
        this.gatewayLinkId = reported.linkId();
        this.confirmedBy = confirmedBy;
        this.invoiceId = invoiceId;
        this.studentId = studentId;
        this.amountPaise = reported.amountPaise();
        this.currency = reported.currency() == null ? "?" : reported.currency();
        this.method = reported.method();
        this.paidAt = reported.paidAt();
    }

    void recorded(Long paymentId) {
        this.status = Status.RECORDED;
        this.paymentId = paymentId;
        this.reason = null;
    }

    void refundDue(String reason) {
        this.status = Status.REFUND_DUE;
        this.reason = reason;
    }

    void refunded(String note, Long by, Instant at) {
        this.status = Status.REFUNDED;
        this.refundNote = note;
        this.refundedBy = by;
        this.refundedAt = at;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getGateway() {
        return gateway;
    }

    public String getGatewayPaymentId() {
        return gatewayPaymentId;
    }

    public String getGatewayLinkId() {
        return gatewayLinkId;
    }

    public ConfirmedBy getConfirmedBy() {
        return confirmedBy;
    }

    public Long getInvoiceId() {
        return invoiceId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public String getCurrency() {
        return currency;
    }

    public String getMethod() {
        return method;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Status getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public String getRefundNote() {
        return refundNote;
    }

    public Instant getRefundedAt() {
        return refundedAt;
    }
}

package com.schoolmanagement.finance;

/**
 * Where an invoice stands.
 *
 * <p>Derived from the balance rather than set by hand (FEE-9), so it can never
 * disagree with the arithmetic. OVERDUE is the one exception: it depends on
 * today's date as well as the balance.
 */
public enum InvoiceStatus {

    DRAFT,
    ISSUED,
    PARTIALLY_PAID,
    PAID,
    OVERDUE,
    /** Cancelled. Never deleted -- the number stays used. */
    VOID;

    /**
     * Whether payments may still be allocated to this invoice.
     *
     * <p>The same three statuses appear in the repository's JPQL, which cannot
     * call a Java method -- so the definition is unavoidably in two places.
     * Changing one means changing the other.
     */
    public boolean acceptsPayment() {
        return this == ISSUED || this == PARTIALLY_PAID || this == OVERDUE;
    }
}

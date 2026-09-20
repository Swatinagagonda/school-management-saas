package com.schoolmanagement.finance;

/** How money arrived. Mirrored by a CHECK constraint. */
public enum PaymentMethod {

    CASH,
    CHEQUE,
    BANK_TRANSFER,
    CARD,
    /** Reserved for the gateway deferred to v1.1 (FEE-16, assumption A9). */
    ONLINE,
    /** Reserved for the parent wallet deferred to v1.2 (FEE-17). */
    WALLET;

    /**
     * Whether this method should carry a reference.
     *
     * <p>A cheque without its number, or a transfer without a transaction id,
     * cannot be reconciled against a bank statement.
     */
    public boolean requiresReference() {
        return this == CHEQUE || this == BANK_TRANSFER || this == ONLINE;
    }
}

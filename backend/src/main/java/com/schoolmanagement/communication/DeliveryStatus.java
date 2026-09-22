package com.schoolmanagement.communication;

/**
 * The outcome of one delivery attempt.
 *
 * <p>{@link #SKIPPED} exists so the unimplemented channels can be honest.
 * Recording {@code SENT} for a message no provider ever saw would make the
 * delivery table actively misleading, which is worse than not having one.
 */
public enum DeliveryStatus {

    /** Queued, not yet attempted. */
    PENDING,

    /** Handed to a provider, or -- for IN_APP -- written to the inbox. */
    SENT,

    /** Attempted and rejected. {@code error} carries the reason. */
    FAILED,

    /** Not attempted, and deliberately so. No provider is configured. */
    SKIPPED
}

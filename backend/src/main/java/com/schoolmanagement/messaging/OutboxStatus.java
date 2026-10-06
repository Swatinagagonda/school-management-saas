package com.schoolmanagement.messaging;

/** What became of one message. Mirrored by a CHECK constraint. */
public enum OutboxStatus {

    /** Waiting for its time (quiet hours, a retry gap) and the sender. */
    QUEUED,

    /** Claimed by the sender and with the provider now. */
    SENDING,

    /** The provider accepted it. */
    SENT,

    /** Test mode: written and stored, and nothing left the server. */
    TEST,

    /** The provider refused it, or every attempt failed. */
    FAILED,

    /** Never sent: no usable number, the parent opted out, the daily cap. The detail says which. */
    SKIPPED
}

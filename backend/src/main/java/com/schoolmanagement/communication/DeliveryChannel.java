package com.schoolmanagement.communication;

/**
 * A way of getting a notification to a person (NOT-5).
 *
 * <p>The enum is complete now even though three of the four have no
 * implementation, so that the delivery table, the API and the UI all speak
 * about the same set from the start. Adding a channel later is then an
 * adapter, not a migration.
 */
public enum DeliveryChannel {

    /** The in-app inbox. The only channel that actually delivers today. */
    IN_APP,

    EMAIL,

    SMS,

    WHATSAPP;

    /** Whether a provider account is required before this can deliver. */
    public boolean needsProvider() {
        return this != IN_APP;
    }
}

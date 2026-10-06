package com.schoolmanagement.messaging;

/** Which channel an alert takes. Mirrored by a CHECK constraint. */
public enum AlertRoute {

    /**
     * WhatsApp when the parent has agreed to it, otherwise SMS; and SMS if a
     * WhatsApp message finally fails. The default (owner decision).
     */
    WHATSAPP_THEN_SMS,

    SMS,

    /** WhatsApp only: a parent who has not agreed to WhatsApp is not messaged. */
    WHATSAPP
}

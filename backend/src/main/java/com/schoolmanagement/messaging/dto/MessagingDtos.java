package com.schoolmanagement.messaging.dto;

import com.schoolmanagement.messaging.AlertRoute;
import com.schoolmanagement.messaging.MessageChannel;
import com.schoolmanagement.messaging.OutboxStatus;
import com.schoolmanagement.messaging.ParentAlert;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

/** Parent alerts: settings, the message log, and a guardian's choices. */
public final class MessagingDtos {

    private MessagingDtos() {
    }

    /** A school's parent alert settings, read and written whole. */
    public record Settings(
            boolean absenceEnabled,
            @NotNull AlertRoute absenceRoute,
            boolean feeRemindersEnabled,
            @NotNull AlertRoute feeRoute,
            boolean resultsEnabled,
            @NotNull AlertRoute resultsRoute,
            @Min(value = 0, message = "Days before cannot be negative")
            @Max(value = 30, message = "At most 30 days before") int reminderDaysBefore,
            @Min(value = 1, message = "Repeat at least every day")
            @Max(value = 60, message = "Repeat at most every 60 days") int overdueRepeatDays,
            @Min(value = 0, message = "Overdue reminders cannot be negative")
            @Max(value = 10, message = "At most 10 overdue reminders") int overdueMax,
            boolean remindLateFeeExempt,
            @NotNull LocalTime quietFrom,
            @NotNull LocalTime quietUntil,
            @Min(value = 0, message = "The daily limit cannot be negative")
            @Max(value = 100000, message = "The daily limit is at most 100000") int dailyCap,
            /** "Payment received" after an online payment (STEP 2C-b). */
            boolean paymentReceiptsEnabled) {
    }

    /**
     * One message, as the log shows it.
     *
     * @param phone masked: "+91 ******2345"
     */
    public record Entry(UUID id, Instant createdAt, ParentAlert alert, String studentName, String recipientName,
                        String phone, MessageChannel channel, OutboxStatus status, String detail, String body,
                        int attempts, Instant handedOverAt, boolean canSendAgain) {
    }

    /**
     * Today at a glance.
     *
     * @param testMode     every channel is in test mode: nothing leaves the server
     * @param handedToday  messages handed to a provider today, against the cap
     * @param capReached   the cap stopped messages today
     * @param thisMonth    messages sent (or, in test mode, written) this month
     */
    public record Summary(boolean testMode, String smsProvider, String whatsAppProvider, long handedToday,
                          int dailyCap, boolean capReached, long thisMonth, long queued) {
    }

    /** A guardian's choices, recorded by the office. */
    public record GuardianAlerts(boolean alertsOptOut, boolean whatsappAgreed) {
    }
}

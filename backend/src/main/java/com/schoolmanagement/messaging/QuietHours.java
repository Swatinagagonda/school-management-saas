package com.schoolmanagement.messaging;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * No messages between {@code from} and {@code until} on the school's clock
 * (9 pm to 8 am by default): one raised in that time waits for the morning.
 */
public final class QuietHours {

    private QuietHours() {
    }

    /** The earliest instant at or after {@code at} outside quiet hours. */
    public static Instant nextAllowed(Instant at, ZoneId zone, LocalTime from, LocalTime until) {
        if (from.equals(until)) {
            return at;
        }
        LocalDateTime local = LocalDateTime.ofInstant(at, zone);
        LocalTime time = local.toLocalTime();
        if (from.isAfter(until)) {
            // Across midnight: 21:00 to 08:00.
            if (!time.isBefore(from)) {
                return local.toLocalDate().plusDays(1).atTime(until).atZone(zone).toInstant();
            }
            if (time.isBefore(until)) {
                return local.toLocalDate().atTime(until).atZone(zone).toInstant();
            }
            return at;
        }
        // Within one day: 13:00 to 14:00.
        if (!time.isBefore(from) && time.isBefore(until)) {
            return local.toLocalDate().atTime(until).atZone(zone).toInstant();
        }
        return at;
    }
}

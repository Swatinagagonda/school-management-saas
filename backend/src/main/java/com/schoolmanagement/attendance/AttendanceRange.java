package com.schoolmanagement.attendance;

import com.schoolmanagement.common.error.BusinessRuleException;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * How long a single attendance question may span.
 *
 * <p>Pure: no clock, no repository, no tenant. That is deliberate. The rule
 * was broken by a date arriving, so the rule itself must be testable with
 * dates chosen by the test rather than read from the machine.
 *
 * <p>366, not 200. The longest legitimate question is "this whole academic
 * session", and an Indian session runs April to March, so a leap year needs
 * 366 days inclusive. 200 was chosen for ad-hoc report ranges and never
 * reconciled with the parent portal, which asks for session-start-to-today
 * on every dashboard. That range grows by a day each day: it passed all
 * spring and summer and began failing on day 201 -- 18 October for a session
 * starting 1 April -- leaving every parent and student dashboard broken until
 * the next session began. The cap still refuses someone asking for a decade
 * of registers; it is no longer shorter than the year the product is built
 * around.
 */
public final class AttendanceRange {

    /** Inclusive days: a 366-day span from start to end is allowed. */
    public static final int MAX_DAYS = 366;

    private AttendanceRange() {
    }

    /**
     * Refuses a range that is backwards or longer than {@link #MAX_DAYS}.
     *
     * <p>Both ends count, so 1 April to 1 April is one day and a leap-year
     * session, 1 April to 31 March the next year, is 366.
     */
    public static void requireWithinCap(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessRuleException("The start date must not be after the end date");
        }
        long inclusiveDays = ChronoUnit.DAYS.between(from, to) + 1;
        if (inclusiveDays > MAX_DAYS) {
            throw new BusinessRuleException("A range cannot exceed %d days".formatted(MAX_DAYS));
        }
    }
}

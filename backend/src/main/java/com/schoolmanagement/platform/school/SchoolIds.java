package com.schoolmanagement.platform.school;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The school ID (owner, 2026-11-07): SCH and the school's running number,
 * at least three digits -- SCH001, SCH042, SCH999, then SCH1000.
 */
public final class SchoolIds {

    private static final Pattern ID = Pattern.compile("(?i)^\\s*SCH0*(\\d{1,18})\\s*$");

    private SchoolIds() {
    }

    public static String format(Long number) {
        return number == null ? null : "SCH%03d".formatted(number);
    }

    /** A demo school's ID (V58): DEMO-001, its own series, never an SCH number. */
    public static String formatDemo(Long number) {
        return number == null ? null : "DEMO-%03d".formatted(number);
    }

    /** The running number in an ID as typed ("sch7", "SCH007"), or empty when it is not one. */
    public static Optional<Long> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher m = ID.matcher(text.toUpperCase(Locale.ROOT));
        return m.matches() ? Optional.of(Long.parseLong(m.group(1))) : Optional.empty();
    }
}

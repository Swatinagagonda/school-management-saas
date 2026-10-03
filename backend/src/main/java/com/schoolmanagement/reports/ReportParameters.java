package com.schoolmanagement.reports;

import com.schoolmanagement.common.error.BusinessRuleException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The query string, parsed and validated once.
 *
 * <p>Reports ask for what they need and get a usable value or a 422 naming the
 * parameter. Parsing inside each report would mean five copies of the same
 * date handling and five different messages for the same mistake.
 *
 * <p>Every accessor records what it resolved, so the response can echo the
 * parameters the report actually ran with -- including the ones that were
 * defaulted. A report headed "as of 2026-09-22" when the caller passed no date
 * is the difference between a figure someone can file and a figure they have
 * to re-derive to trust.
 */
public final class ReportParameters {

    private final Map<String, String> raw;
    private final Map<String, String> applied = new LinkedHashMap<>();

    public ReportParameters(Map<String, String> raw) {
        this.raw = raw == null ? Map.of() : raw;
    }

    /**
     * What the report actually used, defaults included, in the order it asked.
     * A copy that keeps that order: {@code Map.copyOf} would not, and "from"
     * and "to" would come out either way round in headings and file names.
     */
    public Map<String, String> applied() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(applied));
    }

    public LocalDate requiredDate(String name) {
        LocalDate value = optionalDate(name);
        if (value == null) {
            throw new BusinessRuleException("%s is required".formatted(name));
        }
        return value;
    }

    public LocalDate optionalDate(String name) {
        String text = trimmed(name);
        if (text == null) {
            return null;
        }
        try {
            LocalDate value = LocalDate.parse(text);
            applied.put(name, value.toString());
            return value;
        } catch (DateTimeParseException e) {
            throw new BusinessRuleException(
                    "%s must be a date in YYYY-MM-DD form, not '%s'".formatted(name, text));
        }
    }

    /** An optional date that falls back to today, recording the value either way. */
    public LocalDate dateOrToday(String name) {
        LocalDate value = optionalDate(name);
        if (value == null) {
            value = LocalDate.now();
            applied.put(name, value.toString());
        }
        return value;
    }

    public UUID requiredId(String name) {
        UUID value = optionalId(name);
        if (value == null) {
            throw new BusinessRuleException("%s is required".formatted(name));
        }
        return value;
    }

    public UUID optionalId(String name) {
        String text = trimmed(name);
        if (text == null) {
            return null;
        }
        try {
            UUID value = UUID.fromString(text);
            applied.put(name, value.toString());
            return value;
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException(
                    "%s must be an identifier, not '%s'".formatted(name, text));
        }
    }

    /**
     * An optional value from a fixed set, matched case-insensitively.
     *
     * <p>The message lists what is allowed. "Invalid status" tells the caller
     * only that they were wrong, not what right would have looked like.
     */
    public <E extends Enum<E>> E optionalEnum(String name, Class<E> type) {
        String text = trimmed(name);
        if (text == null) {
            return null;
        }
        try {
            E value = Enum.valueOf(type, text.toUpperCase());
            applied.put(name, value.name());
            return value;
        } catch (IllegalArgumentException e) {
            String allowed = String.join(", ",
                    java.util.Arrays.stream(type.getEnumConstants()).map(Enum::name).toList());
            throw new BusinessRuleException(
                    "%s must be one of: %s".formatted(name, allowed));
        }
    }

    public YearMonth requiredMonth(String name) {
        String text = trimmed(name);
        if (text == null) {
            throw new BusinessRuleException("%s is required".formatted(name));
        }
        try {
            YearMonth value = YearMonth.parse(text);
            applied.put(name, value.toString());
            return value;
        } catch (DateTimeParseException e) {
            throw new BusinessRuleException(
                    "%s must be a month in YYYY-MM form, not '%s'".formatted(name, text));
        }
    }

    /** Optional free text, trimmed; at most 100 characters. */
    public String optionalText(String name) {
        String text = trimmed(name);
        if (text == null) {
            return null;
        }
        if (text.length() > 100) {
            throw new BusinessRuleException("%s must be at most 100 characters".formatted(name));
        }
        applied.put(name, text);
        return text;
    }

    /**
     * Refuses a backwards range.
     *
     * <p>A start after the end returns zero rows, which reads as "no payments
     * that month" rather than as the typo it is.
     */
    public void requireOrderedRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BusinessRuleException("from must not be after to");
        }
    }

    private String trimmed(String name) {
        String value = raw.get(name);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

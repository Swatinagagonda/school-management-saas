package com.schoolmanagement.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The last check before anything leaves for an AI service (owner,
 * 2026-11-07, kept for the three portals on 2026-11-28): only a class,
 * subject and topic, computed numbers, or a student's typed question may go. If the text looks like it holds an email
 * address, a phone number or an Aadhaar-like number, nothing is sent.
 *
 * <p>It errs on the side of stopping: a notice with the office phone number
 * in it is stopped too, and the person is told to leave the number out and
 * add it after. Marks ("78/100", "92.5%") and dates are not mistaken for
 * phone numbers: those need ten digits in a row.
 */
public final class AiRequestGuard {

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    /**
     * An Indian mobile or landline: ten or more digits, spaces or dashes allowed, with or without +91 / 0. A full
     * stop after it ends a sentence and still counts; only a decimal point (a digit after it) does not.
     */
    private static final Pattern PHONE = Pattern.compile("(?<![\\d.])(\\+?\\d[\\s-]?){10,13}(?!\\d|\\.\\d)");
    /** Twelve digits, as an Aadhaar number is written: 1234 5678 9012. */
    private static final Pattern AADHAAR = Pattern.compile("(?<!\\d)\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}(?!\\d)");

    private AiRequestGuard() {
    }

    /** What looks personal in the text: empty when it may be sent. */
    public static List<String> findings(String text) {
        List<String> found = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return found;
        }
        if (EMAIL.matcher(text).find()) {
            found.add("an email address");
        }
        if (AADHAAR.matcher(text).find()) {
            found.add("an Aadhaar-like number");
        } else if (PHONE.matcher(text).find()) {
            found.add("a phone number");
        }
        return found;
    }

    /** The sentence shown when something was found. */
    public static String message(List<String> findings) {
        return "Not sent to the AI: the text seems to have " + String.join(" and ", findings)
                + ". Leave it out, and add it yourself after the AI has written the rest.";
    }

    /** The same, for a student asking the study helper. */
    public static String studentMessage(List<String> findings) {
        return "Not sent: your question seems to have " + String.join(" and ", findings)
                + ". Never share these here. Leave it out and ask again.";
    }
}

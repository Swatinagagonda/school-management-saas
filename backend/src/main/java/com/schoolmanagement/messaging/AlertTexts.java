package com.schoolmanagement.messaging;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The words of each alert, fixed here with fill-in fields.
 *
 * <p>Fixed because Indian SMS rules (DLT) need every template registered word
 * for word before it can be sent, and WhatsApp templates need Meta's approval:
 * a school editing the text would break both. Short, polite, and never with
 * marks or anything a stranger reading over a shoulder should not see beyond
 * what the alert is for.
 */
public final class AlertTexts {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private AlertTexts() {
    }

    public static String absence(String student, String section, LocalDate date, String school) {
        return "Dear parent, %s (%s) was marked absent on %s. Please contact %s if this is not correct."
                .formatted(student, section, date.format(DAY), school);
    }

    /** @param payUrl the online pay link, or null when the school does not take payments online */
    public static String feeDueSoon(String student, String period, BigDecimal amount, LocalDate due, String school,
                                    String payUrl) {
        return "Dear parent, the %s fee of %s for %s is due on %s. Please ignore this if already paid. - %s%s"
                .formatted(period, rupees(amount), student, due.format(DAY), school, pay(payUrl));
    }

    /** @param payUrl the online pay link, or null when the school does not take payments online */
    public static String feeOverdue(String student, String period, BigDecimal amount, LocalDate due, String school,
                                    String payUrl) {
        return "Dear parent, the %s fee of %s for %s was due on %s and is unpaid. Please pay at the school office or contact %s.%s"
                .formatted(period, rupees(amount), student, due.format(DAY), school, pay(payUrl));
    }

    public static String paymentReceived(String student, String period, BigDecimal amount, String receipt, String school) {
        return "Dear parent, we received %s for %s (%s fee). Receipt %s. Thank you. - %s"
                .formatted(rupees(amount), student, period, receipt, school);
    }

    private static String pay(String payUrl) {
        return payUrl == null ? "" : " Pay online: " + payUrl;
    }

    public static String resultsPublished(String student, String exam, String school) {
        return "Dear parent, the %s results for %s are now published. Please see the parent portal or contact %s."
                .formatted(exam, student, school);
    }

    /** The evening message: the subjects with homework due on the next school day, not the homework itself. */
    public static String homeworkDue(String student, java.util.List<String> subjects, LocalDate due, String school) {
        return "Dear parent, %s has homework due on %s in %s. Please see the parent portal for details. - %s"
                .formatted(student, due.format(DAY), String.join(", ", subjects), school);
    }

    /** One homework the teacher sent at once as urgent. */
    public static String homeworkUrgent(String student, String subject, LocalDate due, String school) {
        return "Dear parent, urgent homework for %s in %s, due on %s. Please see the parent portal for details. - %s"
                .formatted(student, subject, due.format(DAY), school);
    }

    /**
     * "Rs 1,25,000.00": the last three digits, then pairs, as amounts are
     * written in India. (Java's number format groups in threes only.)
     */
    static String rupees(BigDecimal amount) {
        String plain = amount.setScale(2, RoundingMode.HALF_UP).abs().toPlainString();
        String whole = plain.substring(0, plain.indexOf('.'));
        StringBuilder grouped = new StringBuilder();
        int length = whole.length();
        for (int i = 0; i < length; i++) {
            int fromEnd = length - i;
            if (i > 0 && (fromEnd == 3 || (fromEnd > 3 && (fromEnd - 3) % 2 == 0))) {
                grouped.append(',');
            }
            grouped.append(whole.charAt(i));
        }
        return "Rs " + (amount.signum() < 0 ? "-" : "") + grouped + plain.substring(plain.indexOf('.'));
    }
}

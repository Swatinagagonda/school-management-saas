package com.schoolmanagement.messaging;

import java.util.Optional;

/**
 * A guardian's phone as a provider takes it: E.164, "+919845012345".
 *
 * <p>Numbers are kept as people typed them ("98450 12345", "098450-12345",
 * "+91 98450 12345"). An Indian mobile -- ten digits starting 6 to 9, with or
 * without 0 or 91 in front -- becomes +91 and the ten digits; a number written
 * with its own + country code is kept as it is. Anything else, such as a
 * landline without its code, cannot take a message.
 */
public final class MobileNumber {

    private MobileNumber() {
    }

    public static Optional<String> toE164(String typed) {
        if (typed == null || typed.isBlank()) {
            return Optional.empty();
        }
        String trimmed = typed.trim();
        String digits = trimmed.replaceAll("\\D", "");
        if (trimmed.startsWith("+")) {
            if (digits.startsWith("91")) {
                return indian(digits.substring(2));
            }
            return digits.length() >= 8 && digits.length() <= 15 ? Optional.of("+" + digits) : Optional.empty();
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            return indian(digits.substring(2));
        }
        if (digits.length() == 11 && digits.startsWith("0")) {
            return indian(digits.substring(1));
        }
        return indian(digits);
    }

    private static Optional<String> indian(String ten) {
        return ten.length() == 10 && ten.charAt(0) >= '6' && ten.charAt(0) <= '9'
                ? Optional.of("+91" + ten)
                : Optional.empty();
    }

    /** For logs and the message log: "+91 ******2345". The whole number is never logged. */
    public static String mask(String phone) {
        if (phone == null || phone.isBlank()) {
            return "";
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() <= 4) {
            return "****";
        }
        String last = digits.substring(digits.length() - 4);
        String prefix = phone.startsWith("+91") ? "+91 " : phone.startsWith("+") ? "+" : "";
        int hidden = digits.length() - 4 - (prefix.startsWith("+91") ? 2 : 0);
        return prefix + "*".repeat(Math.max(hidden, 2)) + last;
    }
}

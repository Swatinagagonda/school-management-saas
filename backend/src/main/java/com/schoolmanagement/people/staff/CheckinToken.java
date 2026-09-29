package com.schoolmanagement.people.staff;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What the QR code on a staff ID card carries.
 *
 * <p>128 random bits from {@link SecureRandom}, as 32 hex characters -- never
 * the employee number or a database id, so a card cannot be forged from
 * someone's details or guessed by counting. The printed code adds a short
 * prefix, so a scanner pointed at a parcel label or a payment QR rejects it
 * on the phone without asking the server.
 */
public final class CheckinToken {

    /** Written before the token in the QR code. */
    public static final String PREFIX = "SMSTAFF1:";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{32}");

    private CheckinToken() {
    }

    public static String generate() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /** The text encoded in the card's QR code. */
    public static String qrPayload(String token) {
        return PREFIX + token;
    }

    /**
     * The token inside a scanned code, or empty for anything that is not one
     * of our cards. Only the exact shape is accepted, so nothing a scanner
     * reads is ever used in a query unchecked.
     */
    public static Optional<String> fromScan(String scanned) {
        if (scanned == null) {
            return Optional.empty();
        }
        String text = scanned.trim();
        if (text.startsWith(PREFIX)) {
            text = text.substring(PREFIX.length());
        }
        return TOKEN.matcher(text).matches() ? Optional.of(text) : Optional.empty();
    }
}

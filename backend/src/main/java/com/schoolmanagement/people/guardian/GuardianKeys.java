package com.schoolmanagement.people.guardian;

/**
 * How a phone number is compared when looking for a parent on file.
 *
 * <p>These must agree with the expressions in {@link GuardianRepository#findMatches}
 * and the V16 indexes: the same number typed as "+91 98765 43210" and
 * "09876543210" must produce the same key.
 */
public final class GuardianKeys {

    /** Shorter than this and a "match" is more likely coincidence than family. */
    private static final int MIN_PHONE_DIGITS = 7;
    private static final int PHONE_KEY_LENGTH = 10;

    private GuardianKeys() {
    }

    /** The last ten digits, or null if there are too few to mean anything. */
    public static String phoneKey(String phone) {
        if (phone == null) {
            return null;
        }
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() < MIN_PHONE_DIGITS) {
            return null;
        }
        return digits.length() <= PHONE_KEY_LENGTH ? digits : digits.substring(digits.length() - PHONE_KEY_LENGTH);
    }
}

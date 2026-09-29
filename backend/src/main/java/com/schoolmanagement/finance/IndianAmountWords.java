package com.schoolmanagement.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An amount in words, the way a receipt in India writes it:
 * "Rupees One Lakh Twenty Thousand Five Hundred and Fifty Paise Only".
 *
 * <p>Indian grouping, not Western: 1,20,500 is "One Lakh Twenty Thousand Five
 * Hundred", never "One Hundred Twenty Thousand". A parent checks the words
 * against the figures, so they must read the way the figures are written.
 */
public final class IndianAmountWords {

    private static final String[] ONES = {
            "Zero", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
            "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
            "Seventeen", "Eighteen", "Nineteen"};

    private static final String[] TENS = {
            "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

    private IndianAmountWords() {
        // Utility.
    }

    /**
     * Rupees and paise in words. A negative amount (a reversal) is written as
     * "Minus ...", so the printed reversal cannot be mistaken for money taken.
     */
    public static String rupees(BigDecimal amount) {
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        boolean negative = value.signum() < 0;
        value = value.abs();

        long rupees = value.longValue();
        int paise = value.remainder(BigDecimal.ONE).movePointRight(2).intValue();

        StringBuilder words = new StringBuilder(negative ? "Minus " : "");
        if (rupees == 0 && paise > 0) {
            words.append(below100(paise)).append(" Paise");
        } else {
            words.append("Rupees ").append(whole(rupees));
            if (paise > 0) {
                words.append(" and ").append(below100(paise)).append(" Paise");
            }
        }
        return words.append(" Only").toString();
    }

    /** A whole number in Indian grouping: crore, lakh, thousand, hundred. */
    static String whole(long number) {
        if (number == 0) {
            return ONES[0];
        }
        StringBuilder words = new StringBuilder();
        long crore = number / 1_00_00_000;
        long rest = number % 1_00_00_000;

        if (crore > 0) {
            // Above 99 crore the crore count itself is grouped the same way:
            // 1,50,00,00,000 is "One Hundred Fifty Crore".
            append(words, whole(crore) + " Crore");
        }
        int lakh = (int) (rest / 1_00_000);
        rest %= 1_00_000;
        int thousand = (int) (rest / 1_000);
        rest %= 1_000;
        int hundred = (int) (rest / 100);
        int remainder = (int) (rest % 100);

        if (lakh > 0) {
            append(words, below100(lakh) + " Lakh");
        }
        if (thousand > 0) {
            append(words, below100(thousand) + " Thousand");
        }
        if (hundred > 0) {
            append(words, ONES[hundred] + " Hundred");
        }
        if (remainder > 0) {
            append(words, below100(remainder));
        }
        return words.toString();
    }

    private static String below100(int number) {
        if (number < 20) {
            return ONES[number];
        }
        return number % 10 == 0
                ? TENS[number / 10]
                : TENS[number / 10] + " " + ONES[number % 10];
    }

    private static void append(StringBuilder words, String part) {
        if (!words.isEmpty()) {
            words.append(' ');
        }
        words.append(part);
    }
}

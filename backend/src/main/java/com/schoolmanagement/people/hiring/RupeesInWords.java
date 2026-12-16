package com.schoolmanagement.people.hiring;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** An amount in rupees in words, the Indian way: "Rupees Forty-Five Thousand only", with lakhs and crores. */
final class RupeesInWords {

    private static final String[] ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
            "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
    private static final String[] TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

    private RupeesInWords() {
    }

    static String of(BigDecimal amount) {
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        long rupees = value.longValue();
        int paise = value.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        StringBuilder out = new StringBuilder("Rupees ").append(rupees == 0 ? "Zero" : words(rupees));
        if (paise > 0) {
            out.append(" and ").append(below100(paise)).append(" Paise");
        }
        return out.append(" only").toString();
    }

    private static String words(long n) {
        StringBuilder out = new StringBuilder();
        long crore = n / 10_000_000;
        n %= 10_000_000;
        long lakh = n / 100_000;
        n %= 100_000;
        long thousand = n / 1_000;
        n %= 1_000;
        long hundred = n / 100;
        long rest = n % 100;
        if (crore > 0) {
            out.append(words(crore)).append(" Crore ");
        }
        if (lakh > 0) {
            out.append(below100((int) lakh)).append(" Lakh ");
        }
        if (thousand > 0) {
            out.append(below100((int) thousand)).append(" Thousand ");
        }
        if (hundred > 0) {
            out.append(ONES[(int) hundred]).append(" Hundred ");
        }
        if (rest > 0) {
            out.append(below100((int) rest));
        }
        return out.toString().strip();
    }

    private static String below100(int n) {
        if (n < 20) {
            return ONES[n];
        }
        return TENS[n / 10] + (n % 10 == 0 ? "" : "-" + ONES[n % 10]);
    }
}

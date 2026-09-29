package com.schoolmanagement.finance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Amount in words, Indian style")
class IndianAmountWordsTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "0|Rupees Zero Only",
            "7|Rupees Seven Only",
            "15|Rupees Fifteen Only",
            "40|Rupees Forty Only",
            "99|Rupees Ninety Nine Only",
            "100|Rupees One Hundred Only",
            "5000|Rupees Five Thousand Only",
            "12345|Rupees Twelve Thousand Three Hundred Forty Five Only",
            "100000|Rupees One Lakh Only",
            "120500|Rupees One Lakh Twenty Thousand Five Hundred Only",
            "9999999|Rupees Ninety Nine Lakh Ninety Nine Thousand Nine Hundred Ninety Nine Only",
            "10000000|Rupees One Crore Only",
            "123456789|Rupees Twelve Crore Thirty Four Lakh Fifty Six Thousand Seven Hundred Eighty Nine Only",
            "1500000000|Rupees One Hundred Fifty Crore Only",
    })
    void wholeRupees(String amount, String words) {
        assertThat(IndianAmountWords.rupees(new BigDecimal(amount))).isEqualTo(words);
    }

    @Test
    @DisplayName("paise are written after the rupees")
    void paise() {
        assertThat(IndianAmountWords.rupees(new BigDecimal("2500.50")))
                .isEqualTo("Rupees Two Thousand Five Hundred and Fifty Paise Only");
        assertThat(IndianAmountWords.rupees(new BigDecimal("0.05")))
                .isEqualTo("Five Paise Only");
    }

    @Test
    @DisplayName("a reversal reads as minus, so it cannot pass for money taken")
    void negative() {
        assertThat(IndianAmountWords.rupees(new BigDecimal("-2000.00")))
                .isEqualTo("Minus Rupees Two Thousand Only");
    }
}

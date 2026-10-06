package com.schoolmanagement.messaging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Parent alert rules: numbers, quiet hours, wording")
class MessagingRulesTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final LocalTime NINE_PM = LocalTime.of(21, 0);
    private static final LocalTime EIGHT_AM = LocalTime.of(8, 0);

    @Test
    @DisplayName("an Indian mobile in any common form becomes +91 and ten digits; a landline cannot take a message")
    void numbers() {
        assertThat(MobileNumber.toE164("98450 12345")).contains("+919845012345");
        assertThat(MobileNumber.toE164("098450-12345")).contains("+919845012345");
        assertThat(MobileNumber.toE164("+91 98450 12345")).contains("+919845012345");
        assertThat(MobileNumber.toE164("91 9845012345")).contains("+919845012345");
        assertThat(MobileNumber.toE164("+44 7700 900123")).contains("+447700900123");
        assertThat(MobileNumber.toE164("0821 234567")).isEqualTo(Optional.empty());
        assertThat(MobileNumber.toE164("12345")).isEmpty();
        assertThat(MobileNumber.toE164("+91 12345 67890")).isEmpty();
        assertThat(MobileNumber.toE164(null)).isEmpty();
        assertThat(MobileNumber.mask("+919845012345")).isEqualTo("+91 ******2345");
    }

    @Test
    @DisplayName("quiet from 9 pm to 8 am: a message raised in that time waits for 8 am")
    void quietHours() {
        assertThat(at(22, 30)).isEqualTo(local(1, 8, 0));
        assertThat(at(6, 0)).isEqualTo(local(0, 8, 0));
        assertThat(at(21, 0)).isEqualTo(local(1, 8, 0));
        assertThat(at(8, 0)).isEqualTo(local(0, 8, 0));
        assertThat(at(14, 15)).isEqualTo(local(0, 14, 15));
        // No quiet hours when the two times are the same.
        Instant noon = local(0, 12, 0);
        assertThat(QuietHours.nextAllowed(noon, IST, LocalTime.MIDNIGHT, LocalTime.MIDNIGHT)).isEqualTo(noon);
    }

    @Test
    @DisplayName("amounts are in rupees, grouped the Indian way")
    void rupees() {
        assertThat(AlertTexts.rupees(new BigDecimal("125000"))).isEqualTo("Rs 1,25,000.00");
        assertThat(AlertTexts.rupees(new BigDecimal("5000.5"))).isEqualTo("Rs 5,000.50");
    }

    private static Instant at(int hour, int minute) {
        return QuietHours.nextAllowed(local(0, hour, minute), IST, NINE_PM, EIGHT_AM);
    }

    private static Instant local(int plusDays, int hour, int minute) {
        return ZonedDateTime.of(2026, 10, 6, hour, minute, 0, 0, IST).plusDays(plusDays).toInstant();
    }
}

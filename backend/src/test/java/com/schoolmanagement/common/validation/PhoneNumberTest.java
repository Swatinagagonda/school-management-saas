package com.schoolmanagement.common.validation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Phone number rule")
class PhoneNumberTest {

    private final PhoneNumber.Validator validator = new PhoneNumber.Validator();

    @ParameterizedTest
    @ValueSource(strings = {"+91 98450 12345", "09845012345", "98450-12345", "(080) 2345 6789", "080-23456789", "1234567"})
    @DisplayName("accepts numbers as people write them")
    void accepts(String phone) {
        assertThat(validator.isValid(phone, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "+91 98450 12345+91 98450 12345",   // doubled: 24 digits, and a + in the middle
            "123456",                           // too short
            "1234567890123456",                 // 16 digits
            "98450 abc 12345",
            "++919845012345"})
    @DisplayName("refuses doubled, too short, too long or lettered numbers")
    void refuses(String phone) {
        assertThat(validator.isValid(phone, null)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    @DisplayName("blank is left to @NotBlank")
    void blankIsNotItsBusiness(String phone) {
        assertThat(validator.isValid(phone, null)).isTrue();
    }
}

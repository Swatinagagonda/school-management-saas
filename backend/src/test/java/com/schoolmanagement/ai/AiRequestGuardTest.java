package com.schoolmanagement.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Nothing personal leaves for the AI (owner, 2026-11-07; kept for the three portals, 2026-11-28). */
@DisplayName("AI request check")
class AiRequestGuardTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Call the office on 9845012345 for details",
            "Call +91 98450 12345",
            "Ring 080-2345-6789-0",
            "Write to office@school.test",
            "Aadhaar 1234 5678 9012",
            // At the end of a sentence (2026-11-28): the teacher's request ends "Topic: ... ."
            "Topic: call 9845012345.",
            "My number is 9845012345. Explain fractions"})
    @DisplayName("an email, a phone number or an Aadhaar-like number stops the request")
    void stopped(String text) {
        assertThat(AiRequestGuard.findings(text)).isNotEmpty();
        assertThat(AiRequestGuard.message(AiRequestGuard.findings(text))).startsWith("Not sent to the AI");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "School closed on 15/08/2026 for Independence Day",
            "Student A: Mathematics 78/100, Science 92.5%, English 64/100",
            "Fees due by 10 November. Late fee 50 rupees a day.",
            "Parents meeting at 10:30 in Room 12",
            "Class: Grade 5. Subject: Mathematics. Topic: Fractions."})
    @DisplayName("school-wide wording, marks and dates go through")
    void allowed(String text) {
        assertThat(AiRequestGuard.findings(text)).isEmpty();
    }

    @Test
    @DisplayName("an empty request has nothing to find")
    void empty() {
        assertThat(AiRequestGuard.findings(null)).isEmpty();
        assertThat(AiRequestGuard.findings("  ")).isEmpty();
    }
}

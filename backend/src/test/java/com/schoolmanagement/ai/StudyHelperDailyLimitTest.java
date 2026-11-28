package com.schoolmanagement.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** At most 20 study-helper questions per student a day, kept in memory with no readable user (owner, 2026-11-28). */
@DisplayName("Study helper daily limit")
class StudyHelperDailyLimitTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 28);

    @Test
    @DisplayName("twenty a day, then no more; another student and the next day start afresh")
    void twentyADay() {
        StudyHelperDailyLimit limit = new StudyHelperDailyLimit();
        for (int i = 0; i < StudyHelperDailyLimit.PER_DAY; i++) {
            assertThat(limit.allowed(1L, 7L, TODAY)).isTrue();
            limit.count(1L, 7L, TODAY);
        }
        assertThat(limit.allowed(1L, 7L, TODAY)).isFalse();
        assertThat(limit.allowed(1L, 8L, TODAY)).as("another student").isTrue();
        assertThat(limit.allowed(2L, 7L, TODAY)).as("the same account number in another school").isTrue();
        assertThat(limit.allowed(1L, 7L, TODAY.plusDays(1))).as("the next day").isTrue();
    }

    @Test
    @DisplayName("the count is not kept under the student's account number")
    @SuppressWarnings("unchecked")
    void noReadableUser() throws Exception {
        StudyHelperDailyLimit limit = new StudyHelperDailyLimit();
        limit.count(1L, 4242L, TODAY);
        Field field = StudyHelperDailyLimit.class.getDeclaredField("counts");
        field.setAccessible(true);
        Map<String, Integer> counts = (Map<String, Integer>) field.get(limit);
        assertThat(counts).hasSize(1);
        assertThat(counts.keySet().iterator().next()).doesNotContain("4242").hasSize(64);
    }
}

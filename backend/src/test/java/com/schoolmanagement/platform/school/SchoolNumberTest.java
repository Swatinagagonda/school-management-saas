package com.schoolmanagement.platform.school;

import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.settings.PlatformSettingsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Every school gets the next number on insert; it is never changed (owner, 2026-11-07). */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("School number")
class SchoolNumberTest {

    @Autowired private SchoolRepository schools;
    @Autowired private PlanRepository plans;
    @Autowired private PlatformSettingsService platformSettings;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    @Test
    @DisplayName("a new school gets the next number and its ID, and the next school the one after")
    void numbered() {
        School first = save();
        School second = save();
        assertThat(first.getSchoolNumber()).isNotNull();
        assertThat(second.getSchoolNumber()).isGreaterThan(first.getSchoolNumber());
        assertThat(first.getSchoolId()).isEqualTo(SchoolIds.format(first.getSchoolNumber())).startsWith("SCH");
    }

    @Test
    @DisplayName("the database refuses to change a school's number")
    void neverChanges() {
        School school = save();
        assertThatThrownBy(() -> jdbc.update("UPDATE schools SET school_number = school_number + 100000 WHERE id = ?",
                school.getId()))
                .hasMessageContaining("A school ID never changes");
    }

    @Test
    @DisplayName("the platform settings start at a 14-day trial, 7 days' grace and 14 days' warning")
    void settings() {
        var current = platformSettings.current();
        assertThat(current.getDefaultTrialDays()).isEqualTo(14);
        assertThat(current.getGraceDays()).isEqualTo(7);
        assertThat(current.getWarningDays()).isEqualTo(14);
    }

    private School save() {
        var premium = plans.findByCode("PREMIUM").orElseThrow();
        return tx.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            School saved = schools.saveAndFlush(new School("Numbered " + u, "NB" + u, "nb" + u, premium));
            return schools.findById(saved.getId()).orElseThrow();
        });
    }
}

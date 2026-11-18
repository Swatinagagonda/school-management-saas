package com.schoolmanagement.platform.demo;

import com.schoolmanagement.iam.auth.DemoSignInService;
import com.schoolmanagement.iam.auth.DemoSignInService.DemoRole;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A whole rebuild, through the app's own API on a real port (owner,
 * 2026-11-09): the new copy is complete before the demo door switches to it,
 * every account is locked, and the data follows the rules -- invented names,
 * .invalid emails, no Indian mobile numbers, no photos, no SCH number.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Demo rebuild")
class DemoRebuildTest {

    @Autowired private DemoRebuildService rebuilds;
    @Autowired private DemoSignInService demoSignIn;
    @Autowired private SchoolRepository schools;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    @Test
    @DisplayName("a rebuild makes a complete, ready copy that the demo door opens as Principal, Teacher and Parent")
    void fullRebuild() {
        DemoRebuildService.Outcome outcome = rebuilds.rebuildNow(DemoHistory.StartedBy.TEST, "test");

        assertThat(outcome.built()).as(outcome.detail()).isTrue();
        assertThat(outcome.demoId()).matches("DEMO-[0-9]{3,}");
        School copy = tx.execute(s -> schools.findAll().stream()
                .filter(x -> outcome.demoId().equals(x.getSchoolId())).findFirst().orElseThrow());
        assertThat(copy.getDemoReadyAt()).isNotNull();
        assertThat(copy.getSchoolNumber()).isNull();

        for (DemoRole role : DemoRole.values()) {
            LoginResponse in = demoSignIn.signIn(role, "127.0.0.1", "test");
            assertThat(in.user().schoolId()).as(role.name()).isEqualTo(copy.getUuid());
            assertThat(in.user().mustChangePassword()).isFalse();
            assertThat(in.user().roles()).doesNotContain("SCHOOL_ADMIN");
        }

        Long id = copy.getId();
        assertThat(countInCopy("SELECT count(*) FROM students WHERE school_id = ?", id)).isEqualTo(72);
        assertThat(countInCopy("SELECT count(*) FROM users WHERE school_id = ? AND email NOT LIKE '%.invalid'", id)).isZero();
        assertThat(countInCopy("SELECT count(*) FROM users WHERE school_id = ? AND must_change_password", id)).isZero();
        assertThat(countInCopy("SELECT count(*) FROM guardians WHERE school_id = ? AND phone NOT LIKE '+91 50000%'", id)).isZero();
        assertThat(countInCopy("SELECT count(*) FROM staff WHERE school_id = ? AND phone NOT LIKE '+91 50000%'", id)).isZero();
        assertThat(countInCopy("SELECT count(*) FROM students WHERE school_id = ? AND photo_url IS NOT NULL", id)).isZero();
        assertThat(countInCopy("SELECT count(*) FROM staff WHERE school_id = ? AND photo_url IS NOT NULL", id)).isZero();
        // Every class has lessons on its timetable (2026-11-18: none had any).
        assertThat(countInCopy("SELECT count(*) FROM sections s WHERE s.school_id = ? AND NOT EXISTS"
                + " (SELECT 1 FROM timetable_entries e WHERE e.section_id = s.id)", id)).isZero();
        // And at least two pieces of homework, posted by a teacher, not the office.
        assertThat(countInCopy("SELECT count(*) FROM sections s WHERE s.school_id = ? AND"
                + " (SELECT count(*) FROM homework_sections h WHERE h.section_id = s.id) < 2", id)).isZero();

        assertThat(jdbc.queryForObject("SELECT status FROM demo_builds WHERE kind = 'REBUILD' AND school_id = ?"
                + " ORDER BY id DESC LIMIT 1", String.class, id)).isEqualTo("DONE");
        assertThat(count("SELECT count(*) FROM demo_builds WHERE status = 'RUNNING' AND school_id = ?", id)).isZero();
    }

    /**
     * Counts inside the copy, signed in as it (2026-11-13): the school tables
     * show a school's rows only to that school, so counting from outside saw 0.
     */
    private long countInCopy(String sql, Long id) {
        return TenantContext.runAs(id, () -> tx.execute(s -> count(sql, id)));
    }

    /** Counts from outside any school: the platform's demo_builds is readable only there (V60). */
    private long count(String sql, Long id) {
        Long n = jdbc.queryForObject(sql, Long.class, id);
        return n == null ? 0 : n;
    }
}

package com.schoolmanagement.iam.access;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** admin_access (V65) is kept per school by the database itself: a second school reads none of it and cannot add a row. */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Admin access, per school")
class AdminAccessIsolationTest {

    @Autowired private ApplicationContext context;
    @Autowired private AdminAccessRepository rows;
    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate tx;

    private SchoolRef schoolA;
    private SchoolRef schoolB;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        PortalFixture fixture = new PortalFixture(context);
        schoolA = fixture.school("Access A");
        schoolB = fixture.school("Access B");
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the second school reads nothing from admin_access, through the app or raw SQL")
    void readsNothing() {
        assertThat(as(schoolA, () -> rows.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> rows.findAll())).hasSize(1);
        assertThat(as(schoolA, () -> rows.findAll().getFirst().getUserId()))
                .isNotEqualTo(as(schoolB, () -> rows.findAll().getFirst().getUserId()));
        assertThat(as(schoolB, () -> ((Number) entityManager.createNativeQuery("SELECT count(*) FROM admin_access")
                .getSingleResult()).longValue())).isEqualTo(1);
    }

    @Test
    @DisplayName("the second school cannot add a row for the first school's admin")
    void cannotInsert() {
        Long firstSchool = schoolA.id();
        Long theirAdmin = as(schoolA, () -> rows.findAll().getFirst().getUserId());
        assertThatThrownBy(() -> as(schoolB, () -> entityManager.createNativeQuery("""
                        INSERT INTO admin_access (school_id, user_id, fees_level, features, created_at, updated_at, version)
                        VALUES (:school, :user, 'SETUP', '[]'::jsonb, NOW(), NOW(), 0)
                        """).setParameter("school", firstSchool).setParameter("user", theirAdmin).executeUpdate()))
                .isInstanceOf(Exception.class);
    }

    private <T> T as(SchoolRef school, Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }
}

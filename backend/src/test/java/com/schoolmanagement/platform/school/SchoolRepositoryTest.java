package com.schoolmanagement.platform.school;

import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.support.PostgresDataJpaTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PostgresDataJpaTest
@DisplayName("SchoolRepository")
class SchoolRepositoryTest {

    @Autowired
    private SchoolRepository schoolRepository;

    @Autowired
    private PlanRepository planRepository;

    @Autowired
    private EntityManager entityManager;

    private Plan freePlan;

    @BeforeEach
    void setUp() {
        freePlan = planRepository.findByCode("FREE").orElseThrow();
    }

    private School newSchool(String name, String code, String subdomain) {
        return new School(name, code, subdomain, freePlan);
    }

    @Test
    @DisplayName("persists a school and assigns a database-generated UUID")
    void persistsAndAssignsUuid() {
        School saved = schoolRepository.saveAndFlush(
                newSchool("Green Valley School", "GVS", "greenvalley"));

        // The uuid column has a database default, so the value only exists
        // after the row is written. A refresh pulls it back into the entity.
        entityManager.refresh(saved);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getUuid()).isNotNull();
        assertThat(saved.getName()).isEqualTo("Green Valley School");
    }

    @Test
    @DisplayName("defaults to TRIAL status with PKR and Asia/Karachi")
    void appliesSensibleDefaults() {
        School saved = schoolRepository.saveAndFlush(
                newSchool("Default School", "DEF", "defaults"));

        assertThat(saved.getStatus()).isEqualTo(SchoolStatus.TRIAL);
        assertThat(saved.getCurrency()).isEqualTo("PKR");
        assertThat(saved.getTimezone()).isEqualTo("Asia/Karachi");
        assertThat(saved.getLocale()).isEqualTo("en");
    }

    @Test
    @DisplayName("finds a school by its public UUID")
    void findsByUuid() {
        School saved = schoolRepository.saveAndFlush(newSchool("Lookup", "LKP", "lookup"));
        entityManager.refresh(saved);

        assertThat(schoolRepository.findByUuid(saved.getUuid()))
                .isPresent()
                .get()
                .extracting(School::getCode)
                .isEqualTo("LKP");
    }

    @Test
    @DisplayName("finds a school by subdomain")
    void findsBySubdomain() {
        schoolRepository.saveAndFlush(newSchool("Sub", "SUB", "subdomain-test"));

        assertThat(schoolRepository.findBySubdomain("subdomain-test")).isPresent();
        assertThat(schoolRepository.findBySubdomain("no-such-school")).isEmpty();
    }

    @Test
    @DisplayName("rejects a duplicate subdomain")
    void rejectsDuplicateSubdomain() {
        schoolRepository.saveAndFlush(newSchool("First", "ONE", "sameslug"));

        assertThatThrownBy(() ->
                schoolRepository.saveAndFlush(newSchool("Second", "TWO", "sameslug")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("rejects a duplicate school code")
    void rejectsDuplicateCode() {
        schoolRepository.saveAndFlush(newSchool("First", "DUP", "first-slug"));

        assertThatThrownBy(() ->
                schoolRepository.saveAndFlush(newSchool("Second", "DUP", "second-slug")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /**
     * Uppercase, underscores and leading/trailing hyphens are all invalid DNS
     * labels. The CHECK constraint catches them even if a service forgets to.
     *
     * <p>Parameterised rather than a loop on purpose: a failed statement aborts
     * the whole PostgreSQL transaction, so a second violation in the same
     * transaction reports "current transaction is aborted" instead of its own
     * constraint error. Each case therefore needs its own transaction, and
     * every parameterised invocation gets one.
     */
    @ParameterizedTest(name = "rejects subdomain \"{0}\"")
    @ValueSource(strings = {"Has-Upper", "under_score", "-leading", "trailing-", "has space", "dot.dot"})
    @DisplayName("rejects a subdomain that is not a valid DNS label")
    void rejectsInvalidSubdomainFormat(String invalidSubdomain) {
        assertThatThrownBy(() ->
                schoolRepository.saveAndFlush(newSchool("Bad", "BAD", invalidSubdomain)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest(name = "accepts subdomain \"{0}\"")
    @ValueSource(strings = {"greenvalley", "green-valley", "school123", "a", "a1"})
    @DisplayName("accepts a valid DNS label")
    void acceptsValidSubdomainFormat(String validSubdomain) {
        School saved = schoolRepository.saveAndFlush(newSchool("Good", "GOOD", validSubdomain));

        assertThat(saved.getSubdomain()).isEqualTo(validSubdomain);
    }

    @Test
    @DisplayName("checks subdomain existence case-insensitively")
    void checksSubdomainCaseInsensitively() {
        schoolRepository.saveAndFlush(newSchool("Case", "CSE", "casecheck"));

        assertThat(schoolRepository.existsBySubdomainIgnoreCase("casecheck")).isTrue();
        assertThat(schoolRepository.existsBySubdomainIgnoreCase("CaseCheck")).isTrue();
        assertThat(schoolRepository.existsBySubdomainIgnoreCase("other")).isFalse();
    }

    @Test
    @DisplayName("status governs whether login and writes are permitted")
    void statusGovernsAccess() {
        School school = schoolRepository.saveAndFlush(newSchool("Status", "STS", "statuscheck"));

        assertThat(school.permitsLogin()).isTrue();
        assertThat(school.permitsWrites()).isTrue();

        school.setStatus(SchoolStatus.PAST_DUE);
        assertThat(school.permitsLogin()).isTrue();
        assertThat(school.permitsWrites()).isFalse();

        school.setStatus(SchoolStatus.SUSPENDED);
        assertThat(school.permitsLogin()).isFalse();
        assertThat(school.permitsWrites()).isFalse();
    }

    @Test
    @DisplayName("keeps the plan association and its limits reachable")
    void keepsPlanAssociation() {
        School saved = schoolRepository.saveAndFlush(newSchool("Planned", "PLN", "planned"));
        entityManager.flush();
        entityManager.clear();

        School reloaded = schoolRepository.findById(saved.getId()).orElseThrow();

        assertThat(reloaded.getPlan().getCode()).isEqualTo("FREE");
        assertThat(reloaded.getPlan().allowsStudentCount(101)).isFalse();
    }

    @Test
    @DisplayName("counts schools by status")
    void countsByStatus() {
        long before = schoolRepository.countByStatus(SchoolStatus.TRIAL);

        schoolRepository.saveAndFlush(newSchool("Counted", "CNT", "counted"));

        assertThat(schoolRepository.countByStatus(SchoolStatus.TRIAL)).isEqualTo(before + 1);
    }
}

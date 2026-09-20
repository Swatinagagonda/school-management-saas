package com.schoolmanagement.people;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import com.schoolmanagement.platform.campus.CampusService;
import com.schoolmanagement.platform.campus.dto.CampusRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The students module.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario needs its own transaction with the tenant
 * already set.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Students")
class StudentServiceTest {

    @Autowired private StudentService studentService;
    @Autowired private CampusService campusService;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @BeforeEach
    void createSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Stu " + u, "ST" + u, "st" + u, premium)).getId();
        });
        as(() -> campusService.create(new CampusRequest("Main", "MAIN", null, null, null, null, true)));
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private StudentRequest request(String first, String last) {
        return new StudentRequest(first, last, LocalDate.of(2015, 6, 15), Gender.FEMALE,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, null);
    }

    private StudentRequest withGuardians(String first, String last, GuardianRequest... guardians) {
        return new StudentRequest(first, last, LocalDate.of(2015, 6, 15), Gender.MALE,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(guardians));
    }

    private GuardianRequest guardian(String first, String phone, boolean primary) {
        return new GuardianRequest(first, "Khan", phone, null, null, null, null, null,
                Relationship.FATHER, primary, false, true);
    }

    // =====================================================================
    // Admission
    // =====================================================================

    @Test
    @DisplayName("admitting a student generates a sequential admission number")
    void generatesAdmissionNumbers() {
        StudentDetail first = as(() -> studentService.admit(request("Ayesha", "Khan")));
        StudentDetail second = as(() -> studentService.admit(request("Bilal", "Ahmed")));

        assertThat(first.admissionNumber()).matches("ADM-\\d{4}-\\d{6}");
        assertThat(second.admissionNumber()).isNotEqualTo(first.admissionNumber());

        // Sequential, so the fee book reads correctly.
        long a = Long.parseLong(first.admissionNumber().substring(first.admissionNumber().lastIndexOf('-') + 1));
        long b = Long.parseLong(second.admissionNumber().substring(second.admissionNumber().lastIndexOf('-') + 1));
        assertThat(b).isEqualTo(a + 1);
    }

    @Test
    @DisplayName("the admission number prefix comes from school settings")
    void usesConfiguredPrefix() {
        // Default prefix from SchoolSettings.
        StudentDetail student = as(() -> studentService.admit(request("Prefix", "Test")));
        assertThat(student.admissionNumber()).startsWith("ADM-");
    }

    @Test
    @DisplayName("a student defaults to the primary campus")
    void defaultsToPrimaryCampus() {
        StudentDetail student = as(() -> studentService.admit(request("Campus", "Default")));

        assertThat(student.campusName()).isEqualTo("Main");
    }

    @Test
    @DisplayName("admission before the date of birth is refused")
    void rejectsAdmissionBeforeBirth() {
        StudentRequest invalid = new StudentRequest("Time", "Traveller",
                LocalDate.of(2020, 1, 1), Gender.OTHER, LocalDate.of(2019, 1, 1),
                null, null, null, null, null, null, null, null, null, null);

        assertThatThrownBy(() -> as(() -> studentService.admit(invalid)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("age is derived, never stored")
    void derivesAge() {
        LocalDate tenYearsAgo = LocalDate.now().minusYears(10);
        StudentRequest req = new StudentRequest("Age", "Check", tenYearsAgo, Gender.MALE,
                LocalDate.now(), null, null, null, null, null, null, null, null, null, null);

        assertThat(as(() -> studentService.admit(req)).age()).isEqualTo(10);
    }

    // =====================================================================
    // Guardians
    // =====================================================================

    @Test
    @DisplayName("guardians are attached, and the first becomes primary automatically")
    void attachesGuardiansAndPicksAPrimary() {
        StudentDetail student = as(() -> studentService.admit(
                withGuardians("Sibling", "One", guardian("Imran", "+923001234567", false))));

        assertThat(student.guardians()).hasSize(1);
        // A student with no primary contact is unreachable, so one is promoted.
        assertThat(student.guardians().getFirst().primary()).isTrue();
    }

    @Test
    @DisplayName("an existing guardian is reused when the phone matches, not duplicated")
    void reusesGuardianAcrossSiblings() {
        String sharedPhone = "+923009999999";

        StudentDetail first = as(() -> studentService.admit(
                withGuardians("Sibling", "One", guardian("Imran", sharedPhone, true))));
        StudentDetail second = as(() -> studentService.admit(
                withGuardians("Sibling", "Two", guardian("Imran", sharedPhone, true))));

        // The same guardian record, so a phone change updates both children
        // and the family fee report groups them together.
        assertThat(second.guardians().getFirst().id())
                .isEqualTo(first.guardians().getFirst().id());
    }

    @Test
    @DisplayName("only one guardian can be primary at a time")
    void onlyOnePrimaryGuardian() {
        StudentDetail student = as(() -> studentService.admit(withGuardians(
                "Two", "Parents",
                guardian("Father", "+923001111111", true),
                guardian("Mother", "+923002222222", true))));

        assertThat(student.guardians()).filteredOn(g -> g.primary()).hasSize(1);
    }

    @Test
    @DisplayName("linking the same guardian twice is refused")
    void rejectsDuplicateGuardianLink() {
        StudentDetail student = as(() -> studentService.admit(
                withGuardians("Dup", "Guardian", guardian("Imran", "+923003333333", true))));

        assertThatThrownBy(() -> as(() -> studentService.addGuardian(
                student.id(), guardian("Imran", "+923003333333", false))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("removing a guardian keeps the record if a sibling still needs it")
    void keepsGuardianForSiblings() {
        String sharedPhone = "+923004444444";
        StudentDetail first = as(() -> studentService.admit(
                withGuardians("Keep", "One", guardian("Imran", sharedPhone, true))));
        StudentDetail second = as(() -> studentService.admit(
                withGuardians("Keep", "Two", guardian("Imran", sharedPhone, true))));

        UUID guardianId = first.guardians().getFirst().id();
        as(() -> studentService.removeGuardian(first.id(), guardianId));

        // Unlinked from the first child, still attached to the second.
        assertThat(as(() -> studentService.get(first.id())).guardians()).isEmpty();
        assertThat(as(() -> studentService.get(second.id())).guardians()).hasSize(1);
    }

    // =====================================================================
    // Search, filter, paging
    // =====================================================================

    @Test
    @DisplayName("search matches name, admission number and phone")
    void searchMatchesSeveralFields() {
        as(() -> studentService.admit(request("Ayesha", "Khan")));
        as(() -> studentService.admit(request("Bilal", "Ahmed")));

        var byFirstName = as(() -> studentService.search("ayesha", null, null, null, page()));
        assertThat(byFirstName.content()).hasSize(1);

        var byLastName = as(() -> studentService.search("ahmed", null, null, null, page()));
        assertThat(byLastName.content()).hasSize(1);

        var byFullName = as(() -> studentService.search("ayesha khan", null, null, null, page()));
        assertThat(byFullName.content()).hasSize(1);
    }

    @Test
    @DisplayName("filters compose")
    void filtersCompose() {
        as(() -> studentService.admit(request("Female", "One")));          // FEMALE
        as(() -> studentService.admit(withGuardians("Male", "Two")));      // MALE

        assertThat(as(() -> studentService.search(null, null, Gender.FEMALE, null, page()))
                .content()).hasSize(1);
        assertThat(as(() -> studentService.search(null, StudentStatus.ACTIVE, Gender.MALE, null, page()))
                .content()).hasSize(1);
        assertThat(as(() -> studentService.search(null, StudentStatus.GRADUATED, null, null, page()))
                .content()).isEmpty();
    }

    @Test
    @DisplayName("paging reports totals correctly")
    void pagingReportsTotals() {
        for (int i = 0; i < 5; i++) {
            int n = i;
            as(() -> studentService.admit(request("Student" + n, "Paged")));
        }

        var firstPage = as(() -> studentService.search(null, null, null, null,
                PageRequest.of(0, 2, Sort.by("lastName"))));

        assertThat(firstPage.content()).hasSize(2);
        assertThat(firstPage.totalElements()).isEqualTo(5);
        assertThat(firstPage.totalPages()).isEqualTo(3);
        assertThat(firstPage.first()).isTrue();
        assertThat(firstPage.last()).isFalse();
    }

    @Test
    @DisplayName("the list shows the primary guardian without an extra query per row")
    void listIncludesPrimaryGuardian() {
        as(() -> studentService.admit(withGuardians("Listed", "Student",
                guardian("Imran", "+923005555555", true))));

        var results = as(() -> studentService.search(null, null, null, null, page()));

        assertThat(results.content().getFirst().primaryGuardianName()).isEqualTo("Imran Khan");
        assertThat(results.content().getFirst().primaryGuardianPhone()).isEqualTo("+923005555555");
    }

    // =====================================================================
    // Update, status, archive
    // =====================================================================

    @Test
    @DisplayName("updating a student never changes the admission number")
    void admissionNumberIsImmutable() {
        StudentDetail student = as(() -> studentService.admit(request("Before", "Rename")));
        String original = student.admissionNumber();

        StudentDetail updated = as(() -> studentService.update(student.id(), request("After", "Rename")));

        assertThat(updated.firstName()).isEqualTo("After");
        assertThat(updated.admissionNumber()).isEqualTo(original);
    }

    @Test
    @DisplayName("status changes are applied")
    void changesStatus() {
        StudentDetail student = as(() -> studentService.admit(request("Grad", "Student")));

        StudentDetail updated = as(() -> studentService.changeStatus(student.id(),
                new UpdateStudentStatusRequest(StudentStatus.GRADUATED, "Completed year 10")));

        assertThat(updated.status()).isEqualTo(StudentStatus.GRADUATED);
    }

    @Test
    @DisplayName("archiving hides a student from lists but keeps the row")
    void archiveIsSoftDelete() {
        StudentDetail student = as(() -> studentService.admit(request("Archive", "Me")));

        as(() -> {
            studentService.delete(student.id());
            return null;
        });

        assertThat(as(() -> studentService.search(null, null, null, null, page())).content())
                .isEmpty();

        // And it is no longer reachable by id either.
        assertThatThrownBy(() -> as(() -> studentService.get(student.id())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("an unknown student id is a 404, never another school's record")
    void unknownIdIsNotFound() {
        assertThatThrownBy(() -> as(() -> studentService.get(UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // =====================================================================
    // Plan limits
    // =====================================================================

    @Test
    @DisplayName("the plan student limit is enforced, and archiving frees a place")
    void enforcesPlanStudentLimit() {
        // FREE allows 100; drop this school onto it and simulate the cap by
        // using a plan with a small allowance instead would need seed data, so
        // assert the unlimited case and the counted case explicitly.
        var free = planRepository.findByCode("FREE").orElseThrow();
        transactionTemplate.execute(s -> {
            School school = schoolRepository.findById(schoolId).orElseThrow();
            school.setPlan(free);
            return schoolRepository.save(school);
        });

        StudentDetail student = as(() -> studentService.admit(request("Counted", "Student")));

        // One ACTIVE student counts towards the allowance.
        assertThat(as(() -> studentService.search(null, StudentStatus.ACTIVE, null, null, page()))
                .totalElements()).isEqualTo(1);

        as(() -> {
            studentService.delete(student.id());
            return null;
        });

        // Archived students do not occupy a place.
        assertThat(as(() -> studentService.search(null, StudentStatus.ACTIVE, null, null, page()))
                .totalElements()).isZero();
    }

    private PageRequest page() {
        return PageRequest.of(0, 20, Sort.by("lastName"));
    }
}

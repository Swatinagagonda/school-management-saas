package com.schoolmanagement.people;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.common.storage.TestImages;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The staff module.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario needs its own transaction with the tenant
 * already set.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Staff")
class StaffServiceTest {

    private static final String INITIAL_PASSWORD = "InitialPass12345";

    @Autowired private StaffService staffService;
    @Autowired private CampusService campusService;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Value("${app.storage.local-dir}") private String storageDir;

    private Long schoolId;
    /** Unique per run: tests must not depend on a clean database. */
    private String runId;

    @BeforeEach
    void createSchool() {
        TenantContext.clear();
        runId = UUID.randomUUID().toString().substring(0, 8);
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Staff " + u, "SF" + u, "sf" + u, premium)).getId();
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

    private StaffRequest teacher(String first, String last) {
        return new StaffRequest(first, last, Gender.FEMALE, "+923001234567",
                "Senior Teacher", StaffType.TEACHING, LocalDate.of(2020, 4, 1),
                LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc Mathematics", 8, new BigDecimal("75000.00"), null);
    }

    /** Emails are suffixed per run so repeated runs do not collide. */
    private String email(String local) {
        return local + "+" + runId + "@school.test";
    }

    private StaffRequest withLogin(String first, String last, String email, String roleCode) {
        return new StaffRequest(first, last, Gender.MALE, "+923009876543",
                "Accountant", StaffType.ADMIN, LocalDate.of(2021, 1, 15),
                LocalDate.of(1988, 3, 10), null, null, null, null,
                "Finance", "MBA", 5, new BigDecimal("60000.00"),
                new CreateLoginRequest(email, INITIAL_PASSWORD, roleCode));
    }

    private PageRequest page() {
        return PageRequest.of(0, 20, Sort.by("lastName"));
    }

    // =====================================================================
    // Hiring
    // =====================================================================

    @Test
    @DisplayName("hiring generates a sequential employee number")
    void generatesEmployeeNumbers() {
        StaffDetail first = as(() -> staffService.hire(teacher("Ayesha", "Malik")));
        StaffDetail second = as(() -> staffService.hire(teacher("Bilal", "Raza")));

        assertThat(first.employeeNumber()).matches("EMP-\\d{4}-\\d{6}");

        long a = Long.parseLong(first.employeeNumber().substring(first.employeeNumber().lastIndexOf('-') + 1));
        long b = Long.parseLong(second.employeeNumber().substring(second.employeeNumber().lastIndexOf('-') + 1));
        assertThat(b).isEqualTo(a + 1);
    }

    @Test
    @DisplayName("staff default to the primary campus")
    void defaultsToPrimaryCampus() {
        assertThat(as(() -> staffService.hire(teacher("Campus", "Default")).campusName()))
                .isEqualTo("Main");
    }

    @Test
    @DisplayName("salary is stored exactly, not as a float")
    void salaryIsExact() {
        StaffDetail staff = as(() -> staffService.hire(teacher("Exact", "Salary")));

        // 75000.00 survives the round trip to NUMERIC(12,2) and back with no
        // drift. A double would not guarantee that across repeated payroll runs.
        assertThat(staff.basicSalary()).isEqualByComparingTo(new BigDecimal("75000.00"));
        assertThat(staff.basicSalary().scale()).isEqualTo(2);
    }

    @Test
    @DisplayName("years of service and age are derived, never stored")
    void derivesServiceAndAge() {
        StaffDetail staff = as(() -> staffService.hire(teacher("Derived", "Values")));

        assertThat(staff.yearsOfService()).isEqualTo(LocalDate.now().getYear() - 2020 - 1 + 1);
        assertThat(staff.age()).isNotNull();
    }

    @Test
    @DisplayName("an uploaded photo is served from the API, and editing the form keeps it")
    void photoUploadAndEditKeepsIt() {
        StaffDetail staff = as(() -> staffService.hire(teacher("Photo", "Kept")));

        StaffDetail withPhoto = as(() -> staffService.uploadPhoto(staff.id(), TestImages.png(40, 30)));
        assertThat(withPhoto.photoUrl()).startsWith("/staff/" + staff.id() + "/photo?v=");
        var served = as(() -> staffService.photo(staff.id())).orElseThrow();
        assertThat(served.contentType()).isEqualTo("image/jpeg");
        assertThat(ImageType.detect(served.content())).contains(ImageType.JPEG);

        StaffDetail updated = as(() -> staffService.update(staff.id(), teacher("Photo", "Kept")));
        assertThat(updated.photoUrl()).isEqualTo(withPhoto.photoUrl());

        StaffDetail removed = as(() -> staffService.removePhoto(staff.id()));
        assertThat(removed.photoUrl()).isNull();
        assertThat(as(() -> staffService.photo(staff.id()))).isEmpty();
    }

    @Test
    @DisplayName("a staff photo is stored without its camera data")
    void photoLosesMetadata() {
        StaffDetail staff = as(() -> staffService.hire(teacher("Gps", "Stripped")));

        as(() -> staffService.uploadPhoto(staff.id(), TestImages.jpegWithExif(60, 40, 1)));

        byte[] stored = as(() -> staffService.photo(staff.id())).orElseThrow().content();
        assertThat(TestImages.contains(stored, "Exif")).isFalse();
        assertThat(TestImages.contains(stored, TestImages.EXIF_MARKER)).isFalse();
    }

    @Test
    @DisplayName("a replacement that fails to save keeps the old photo, and leaves no stray file")
    void failedReplacementKeepsOldPhoto() throws Exception {
        StaffDetail staff = as(() -> staffService.hire(teacher("Keep", "Mine")));
        as(() -> staffService.uploadPhoto(staff.id(), TestImages.png(40, 30)));
        byte[] before = as(() -> staffService.photo(staff.id())).orElseThrow().content();
        Path folder = Path.of(storageDir, "schools", schoolId.toString(), "staffphotos");
        assertThat(filesIn(folder)).isEqualTo(1);

        // The upload runs, then the change is rolled back -- as a failed save would be.
        TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            staffService.uploadPhoto(staff.id(), TestImages.jpeg(50, 50));
            status.setRollbackOnly();
            return null;
        }));

        assertThat(as(() -> staffService.photo(staff.id())).orElseThrow().content()).isEqualTo(before);
        assertThat(filesIn(folder)).isEqualTo(1);

        // A replacement that is saved removes the old file once committed.
        as(() -> staffService.uploadPhoto(staff.id(), TestImages.jpeg(50, 50)));
        assertThat(filesIn(folder)).isEqualTo(1);
        assertThat(as(() -> staffService.photo(staff.id())).orElseThrow().content()).isNotEqualTo(before);
    }

    private static long filesIn(Path folder) throws java.io.IOException {
        try (var files = Files.list(folder)) {
            return files.count();
        }
    }

    @Test
    @DisplayName("a new card replaces the old QR code, which stops matching; the code is a link to the verify page")
    void reissueCard() {
        StaffDetail staff = as(() -> staffService.hire(teacher("Card", "Holder")));

        var first = as(() -> staffService.card(staff.id()));
        assertThat(first.qrPayload()).matches("HTTPS?://[^/]+/V/[0-9A-F]{32}");

        var second = as(() -> staffService.reissueCard(staff.id()));
        assertThat(second.qrPayload()).isNotEqualTo(first.qrPayload()).matches("HTTPS?://[^/]+/V/[0-9A-F]{32}");
        assertThat(as(() -> staffService.card(staff.id())).qrPayload()).isEqualTo(second.qrPayload());
    }

    @Test
    @DisplayName("joining before the date of birth is refused")
    void rejectsJoiningBeforeBirth() {
        StaffRequest invalid = new StaffRequest("Time", "Traveller", Gender.OTHER, "+923001111111",
                "Teacher", StaffType.TEACHING, LocalDate.of(1985, 1, 1),
                LocalDate.of(1990, 1, 1), null, null, null, null,
                null, null, null, null, null);

        assertThatThrownBy(() -> as(() -> staffService.hire(invalid)))
                .isInstanceOf(BusinessRuleException.class);
    }

    // =====================================================================
    // Login accounts
    // =====================================================================

    @Test
    @DisplayName("hiring with a login creates both records in one transaction")
    void createsLoginAtomically() {
        StaffDetail staff = as(() -> staffService.hire(
                withLogin("Imran", "Sheikh", email("imran"), "ACCOUNTANT")));

        assertThat(staff.hasLogin()).isTrue();
        assertThat(staff.loginEmail()).isEqualTo(email("imran"));
        assertThat(staff.roles()).containsExactly("ACCOUNTANT");
    }

    @Test
    @DisplayName("the initial password is hashed and flagged for replacement")
    void initialPasswordIsHashedAndMustChange() {
        as(() -> staffService.hire(withLogin("Hash", "Check", email("hash"), "TEACHER")));

        var user = transactionTemplate.execute(s ->
                userRepository.findAllByEmail(email("hash")).getFirst());

        assertThat(user.getPasswordHash()).startsWith("$2a$12$");
        assertThat(user.getPasswordHash()).isNotEqualTo(INITIAL_PASSWORD);
        assertThat(passwordEncoder.matches(INITIAL_PASSWORD, user.getPasswordHash())).isTrue();

        // The administrator chose it, so it is a shared secret until replaced.
        assertThat(user.isMustChangePassword()).isTrue();
    }

    @Test
    @DisplayName("the login carries the employee's real name, not a fragment of their email")
    void loginUsesRealName() {
        as(() -> staffService.hire(withLogin("Imran", "Sheikh", email("named"), "TEACHER")));

        var user = transactionTemplate.execute(s ->
                userRepository.findAllByEmail(email("named")).getFirst());

        assertThat(user.getFirstName()).isEqualTo("Imran");
        assertThat(user.getLastName()).isEqualTo("Sheikh");
    }

    @Test
    @DisplayName("a school administrator cannot mint a platform operator")
    void cannotGrantSuperAdmin() {
        // Privilege escalation from one string in a request body. The role is
        // checked against an allow-list rather than looked up blindly.
        assertThatThrownBy(() -> as(() -> staffService.hire(
                withLogin("Escalate", "Me", email("escalate"), "SUPER_ADMIN"))))
                .isInstanceOf(BusinessRuleException.class);

        // Assigned to a typed variable first: passing the lambda result
        // straight into assertThat leaves AssertJ unable to choose between its
        // Optional and Predicate overloads.
        java.util.List<com.schoolmanagement.iam.user.User> created =
                transactionTemplate.execute(s -> userRepository.findAllByEmail(email("escalate")));
        assertThat(created).isEmpty();
    }

    @Test
    @DisplayName("a duplicate login email within the school is refused")
    void rejectsDuplicateLoginEmail() {
        as(() -> staffService.hire(withLogin("First", "One", email("shared"), "TEACHER")));

        assertThatThrownBy(() -> as(() -> staffService.hire(
                withLogin("Second", "Two", email("shared"), "TEACHER"))))
                .isInstanceOf(DuplicateResourceException.class);
    }

    // =====================================================================
    // Status changes and access
    // =====================================================================

    @Test
    @DisplayName("resigning suspends the login so access ends with employment")
    void departureSuspendsLogin() {
        StaffDetail staff = as(() -> staffService.hire(
                withLogin("Leaver", "Person", email("leaver"), "TEACHER")));

        as(() -> staffService.changeStatus(staff.id(),
                new UpdateStaffStatusRequest(StaffStatus.RESIGNED, "Moved abroad")));

        var user = transactionTemplate.execute(s ->
                userRepository.findAllByEmail(email("leaver")).getFirst());

        // A former employee keeping access to student records for months is
        // exactly what this prevents.
        assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
    }

    @Test
    @DisplayName("returning from leave restores access")
    void reinstatementRestoresLogin() {
        StaffDetail staff = as(() -> staffService.hire(
                withLogin("Back", "Again", email("back"), "TEACHER")));

        as(() -> staffService.changeStatus(staff.id(),
                new UpdateStaffStatusRequest(StaffStatus.SUSPENDED, "Under review")));
        as(() -> staffService.changeStatus(staff.id(),
                new UpdateStaffStatusRequest(StaffStatus.ACTIVE, "Cleared")));

        var user = transactionTemplate.execute(s ->
                userRepository.findAllByEmail(email("back")).getFirst());

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    @DisplayName("archiving hides the record and suspends the login")
    void archiveIsSoftDeleteAndRevokesAccess() {
        StaffDetail staff = as(() -> staffService.hire(
                withLogin("Archive", "Me", email("archived"), "TEACHER")));

        as(() -> {
            staffService.archive(staff.id());
            return null;
        });

        assertThat(as(() -> staffService.search(null, null, null, null, null, page())).content())
                .isEmpty();
        assertThatThrownBy(() -> as(() -> staffService.get(staff.id())))
                .isInstanceOf(ResourceNotFoundException.class);

        var user = transactionTemplate.execute(s ->
                userRepository.findAllByEmail(email("archived")).getFirst());
        assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
    }

    // =====================================================================
    // Search and filters
    // =====================================================================

    @Test
    @DisplayName("search matches name, employee number and designation")
    void searchMatchesSeveralFields() {
        as(() -> staffService.hire(teacher("Ayesha", "Malik")));
        as(() -> staffService.hire(withLogin("Imran", "Sheikh", email("search"), "ACCOUNTANT")));

        assertThat(as(() -> staffService.search("ayesha", null, null, null, null, page())).content())
                .hasSize(1);
        assertThat(as(() -> staffService.search("accountant", null, null, null, null, page())).content())
                .hasSize(1);
        assertThat(as(() -> staffService.search("malik", null, null, null, null, page())).content())
                .hasSize(1);
    }

    @Test
    @DisplayName("filters compose")
    void filtersCompose() {
        as(() -> staffService.hire(teacher("Teaching", "One")));
        as(() -> staffService.hire(withLogin("Admin", "Two", email("filters"), "ACCOUNTANT")));

        assertThat(as(() -> staffService.search(null, StaffType.TEACHING, null, null, null, page()))
                .totalElements()).isEqualTo(1);
        assertThat(as(() -> staffService.search(null, StaffType.ADMIN, StaffStatus.ACTIVE, null, null, page()))
                .totalElements()).isEqualTo(1);
        assertThat(as(() -> staffService.search(null, null, StaffStatus.RESIGNED, null, null, page()))
                .totalElements()).isZero();
    }

    @Test
    @DisplayName("the teacher picker returns only active teaching staff")
    void teacherPickerIsFiltered() {
        as(() -> staffService.hire(teacher("Active", "Teacher")));
        as(() -> staffService.hire(withLogin("Office", "Person", email("picker"), "ACCOUNTANT")));

        StaffDetail leaver = as(() -> staffService.hire(teacher("Left", "Teacher")));
        as(() -> staffService.changeStatus(leaver.id(),
                new UpdateStaffStatusRequest(StaffStatus.RESIGNED, null)));

        // Admin staff and departed teachers must not appear in a class-teacher
        // picker, or Phase 8 would let a school assign someone who cannot teach.
        assertThat(as(() -> staffService.listAvailableTeachers()))
                .extracting(s -> s.firstName())
                .containsExactly("Active");
    }

    @Test
    @DisplayName("the list omits salary")
    void listOmitsSalary() {
        as(() -> staffService.hire(teacher("Private", "Pay")));

        var summary = as(() -> staffService.search(null, null, null, null, null, page()))
                .content().getFirst();

        // Salary is on the detail view only. Broadcasting every colleague's
        // pay on a browsable list is hard to walk back.
        assertThat(summary.toString()).doesNotContain("75000");
    }

    @Test
    @DisplayName("an unknown staff id is a 404, never another school's record")
    void unknownIdIsNotFound() {
        assertThatThrownBy(() -> as(() -> staffService.get(UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

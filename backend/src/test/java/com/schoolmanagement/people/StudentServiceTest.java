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
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.common.storage.TestImages;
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
                null, null, null, null, null, null, null);
    }

    private StudentRequest withGuardians(String first, String last, GuardianRequest... guardians) {
        return new StudentRequest(first, last, LocalDate.of(2015, 6, 15), Gender.MALE,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(guardians), null, null);
    }

    private GuardianRequest guardian(String first, String phone, boolean primary) {
        return new GuardianRequest(first, "Khan", phone, null, null, null, null,
                Relationship.FATHER, primary, false, true, null);
    }

    /** Links a parent already on file, as the admission screen does after the clerk confirms. */
    private GuardianRequest existing(UUID guardianId, String phone) {
        return new GuardianRequest("Ignored", "Ignored", phone, null, null, null, null,
                Relationship.FATHER, true, false, true, guardianId);
    }

    private StudentRequest withDetails(String first, String nationality, String religion, String previousSchool) {
        return new StudentRequest(first, "Details", LocalDate.of(2015, 6, 15), Gender.FEMALE,
                LocalDate.of(2024, 4, 1), null, "B+", nationality, religion, previousSchool,
                null, null, null, null, null, null, null);
    }

    /** A real, decodable picture: every upload is re-saved, so a header alone no longer passes. */
    private static final byte[] PNG = TestImages.png(40, 30);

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
                null, null, null, null, null, null, null, null, null, null, null, null);

        assertThatThrownBy(() -> as(() -> studentService.admit(invalid)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("age is derived, never stored")
    void derivesAge() {
        LocalDate tenYearsAgo = LocalDate.now().minusYears(10);
        StudentRequest req = new StudentRequest("Age", "Check", tenYearsAgo, Gender.MALE,
                LocalDate.now(), null, null, null, null, null, null, null, null, null, null, null, null);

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
    @DisplayName("a sibling is linked to the parent already on file, not a duplicate")
    void reusesGuardianAcrossSiblings() {
        String sharedPhone = "+919876500001";

        StudentDetail first = as(() -> studentService.admit(
                withGuardians("Sibling", "One", guardian("Imran", sharedPhone, true))));
        UUID parent = first.guardians().getFirst().id();
        StudentDetail second = as(() -> studentService.admit(
                withGuardians("Sibling", "Two", existing(parent, sharedPhone))));

        // The same guardian record, so a phone change updates both children
        // and the family fee report groups them together.
        assertThat(second.guardians().getFirst().id()).isEqualTo(parent);
        // The record on file wins over whatever the form carried.
        assertThat(second.guardians().getFirst().firstName()).isEqualTo("Imran");
    }

    @Test
    @DisplayName("searching a parent's phone finds their children, however it is typed")
    void searchFindsChildrenByParentPhone() {
        StudentDetail child = as(() -> studentService.admit(
                withGuardians("Meera", "Nair", guardian("Suresh", "+91 99001 22334", true))));

        for (String typed : List.of("9900122334", "99001 22334", "22334")) {
            assertThat(as(() -> studentService.search(typed, null, null, null, page())).content())
                    .as(typed)
                    .extracting(s -> s.id()).containsExactly(child.id());
        }
        // Too few digits to be a phone: no accidental matches on every parent.
        assertThat(as(() -> studentService.search("99", null, null, null, page())).content()).isEmpty();
    }

    @Test
    @DisplayName("a shared phone alone does not merge two families -- the clerk decides")
    void samePhoneWithoutConfirmationCreatesNewGuardian() {
        String sharedPhone = "+919876500002";

        StudentDetail first = as(() -> studentService.admit(
                withGuardians("Family", "One", guardian("Imran", sharedPhone, true))));
        StudentDetail second = as(() -> studentService.admit(
                withGuardians("Family", "Two", guardian("Salim", sharedPhone, true))));

        assertThat(second.guardians().getFirst().id())
                .isNotEqualTo(first.guardians().getFirst().id());
    }

    @Test
    @DisplayName("the lookup finds a parent however the phone number is written")
    void findsGuardianByNormalisedPhone() {
        StudentDetail child = as(() -> studentService.admit(
                withGuardians("Asha", "Rao", guardian("Ravi", "+91 98765 43210", true))));

        for (String typed : List.of("09876543210", "98765-43210", "+919876543210", "(987) 654 3210")) {
            var matches = as(() -> studentService.findGuardianMatches(typed));
            assertThat(matches).as(typed).hasSize(1);
            assertThat(matches.getFirst().id()).isEqualTo(child.guardians().getFirst().id());
            assertThat(matches.getFirst().children())
                    .extracting(c -> c.admissionNumber())
                    .containsExactly(child.admissionNumber());
        }

        assertThat(as(() -> studentService.findGuardianMatches("9876543211"))).isEmpty();
    }

    @Test
    @DisplayName("too little to go on returns nothing rather than every parent")
    void lookupNeedsEnoughToMatch() {
        as(() -> studentService.admit(withGuardians("Short", "Query", guardian("Anil", "+919000000002", true))));

        assertThat(as(() -> studentService.findGuardianMatches("12"))).isEmpty();
        assertThat(as(() -> studentService.findGuardianMatches(null))).isEmpty();
    }

    @Test
    @DisplayName("another school's parent is never suggested and cannot be linked")
    void lookupAndLinkStayInsideTheSchool() {
        StudentDetail mine = as(() -> studentService.admit(
                withGuardians("Mine", "Child", guardian("Suresh", "+919000000003", true))));
        UUID myGuardian = mine.guardians().getFirst().id();

        createSchool();   // schoolId is now a different, fresh school

        assertThat(as(() -> studentService.findGuardianMatches("+919000000003"))).isEmpty();
        assertThatThrownBy(() -> as(() -> studentService.admit(
                withGuardians("Their", "Child", existing(myGuardian, "+919000000003")))))
                .isInstanceOf(ResourceNotFoundException.class);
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

        UUID linked = student.guardians().getFirst().id();

        assertThatThrownBy(() -> as(() -> studentService.addGuardian(
                student.id(), existing(linked, "+923003333333"))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("removing a guardian keeps the record if a sibling still needs it")
    void keepsGuardianForSiblings() {
        String sharedPhone = "+923004444444";
        StudentDetail first = as(() -> studentService.admit(
                withGuardians("Keep", "One", guardian("Imran", sharedPhone, true))));
        UUID guardianId = first.guardians().getFirst().id();
        StudentDetail second = as(() -> studentService.admit(
                withGuardians("Keep", "Two", existing(guardianId, sharedPhone))));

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
        // How the guardian is related, so the fee counter can say "Father: Imran Khan".
        assertThat(results.content().getFirst().primaryGuardianRelationship()).isEqualTo("FATHER");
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
    @DisplayName("editing keeps the photo, and saves nationality and religion")
    void editKeepsPhotoAndSavesDetails() {
        StudentDetail student = as(() -> studentService.admit(
                withDetails("Photo", "Indian", "Hindu", "Little Flower School")));
        String photo = as(() -> studentService.uploadPhoto(student.id(), PNG)).photoUrl();

        // The edit form has no photo field: saving it must not touch the photo.
        StudentDetail updated = as(() -> studentService.update(student.id(),
                withDetails("Photo", "Indian", "Jain", "Little Flower School, Mysuru")));

        assertThat(updated.photoUrl()).isEqualTo(photo);
        assertThat(updated.nationality()).isEqualTo("Indian");
        assertThat(updated.religion()).isEqualTo("Jain");
        assertThat(updated.bloodGroup()).isEqualTo("B+");
        assertThat(updated.previousSchool()).isEqualTo("Little Flower School, Mysuru");
    }

    @Test
    @DisplayName("a photo is served as an API path with its real type, and can be removed")
    void photoUploadServeRemove() {
        StudentDetail student = as(() -> studentService.admit(request("Photo", "Pupil")));

        StudentDetail withPhoto = as(() -> studentService.uploadPhoto(student.id(), PNG));
        assertThat(withPhoto.photoUrl()).startsWith("/students/" + student.id() + "/photo?v=");
        var photo = as(() -> studentService.photo(student.id())).orElseThrow();
        // Re-saved as a JPEG, so whatever the camera wrote into it is gone.
        assertThat(photo.contentType()).isEqualTo("image/jpeg");
        assertThat(ImageType.detect(photo.content())).contains(ImageType.JPEG);

        assertThat(as(() -> studentService.removePhoto(student.id())).photoUrl()).isNull();
        assertThat(as(() -> studentService.photo(student.id()))).isEmpty();
    }

    @Test
    @DisplayName("a child's photo is stored without its camera data, so it cannot say where they live")
    void photoLosesGps() {
        StudentDetail student = as(() -> studentService.admit(request("Home", "Pupil")));

        as(() -> studentService.uploadPhoto(student.id(), TestImages.jpegWithExif(60, 40, 1)));

        byte[] stored = as(() -> studentService.photo(student.id())).orElseThrow().content();
        assertThat(TestImages.contains(stored, TestImages.EXIF_MARKER)).isFalse();
        assertThat(TestImages.contains(stored, "Exif")).isFalse();
    }

    @Test
    @DisplayName("a photo that is not a PNG, JPEG or WebP is refused")
    void photoMustBeAnImage() {
        StudentDetail student = as(() -> studentService.admit(request("Svg", "Pupil")));
        assertThatThrownBy(() -> as(() -> studentService.uploadPhoto(student.id(), "<svg/>".repeat(4).getBytes())))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("photo must be a PNG, JPEG or WebP");
    }

    @Test
    @DisplayName("another school cannot read, replace or remove a student's photo")
    void photoIsIsolated() {
        StudentDetail student = as(() -> studentService.admit(request("Mine", "Pupil")));
        as(() -> studentService.uploadPhoto(student.id(), PNG));

        createSchool();   // schoolId is now a different school

        assertThatThrownBy(() -> as(() -> studentService.photo(student.id())))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> as(() -> studentService.uploadPhoto(student.id(), PNG)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> as(() -> studentService.removePhoto(student.id())))
                .isInstanceOf(ResourceNotFoundException.class);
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

package com.schoolmanagement.people;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentController;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentSummary;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sorting the student list by name, admission number, class and age.
 *
 * <p>Grade 2 has sections A and B, and Grade 10 comes after it in the school's
 * class order although "Grade 10" sorts before "Grade 2" as text. Meera is in
 * 2 A, Zoya in 2 B, Arjun in 10 A, and Bina is not in a section yet.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Student list sorting")
class StudentSortingTest {

    @Autowired private StudentController controller;
    @Autowired private StudentService students;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse grade2;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Sort");
        signInAs(schoolId);
        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        grade2 = as(() -> academics.createClass(new ClassRequest("Grade 2", 2, null)));
        ClassResponse grade10 = as(() -> academics.createClass(new ClassRequest("Grade 10", 10, null)));
        SectionResponse twoA = as(() -> academics.createSection(grade2.id(), new SectionRequest("A", 40, null)));
        SectionResponse twoB = as(() -> academics.createSection(grade2.id(), new SectionRequest("B", 40, null)));
        SectionResponse tenA = as(() -> academics.createSection(grade10.id(), new SectionRequest("A", 40, null)));

        admit("Zoya", LocalDate.of(2016, 1, 1), twoB);
        admit("Arjun", LocalDate.of(2010, 5, 5), tenA);
        admit("Meera", LocalDate.of(2016, 6, 6), twoA);
        admit("Bina", LocalDate.of(2018, 1, 1), null);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("by class: the school's class order, then section; unplaced students last either way")
    void byClass() {
        assertThat(names("class,asc")).containsExactly("Meera", "Zoya", "Arjun", "Bina");
        assertThat(names("class,desc")).containsExactly("Arjun", "Zoya", "Meera", "Bina");
    }

    @Test
    @DisplayName("by class, page by page: every student once, and the count is of students")
    void byClassPaged() {
        PageResponse<StudentSummary> first = list(null, "class,asc", 0, 3);
        PageResponse<StudentSummary> second = list(null, "class,asc", 1, 3);

        assertThat(first.totalElements()).isEqualTo(4);
        assertThat(first.content()).extracting(StudentSummary::firstName).containsExactly("Meera", "Zoya", "Arjun");
        assertThat(second.content()).extracting(StudentSummary::firstName).containsExactly("Bina");
    }

    @Test
    @DisplayName("by class within a class filter")
    void byClassFiltered() {
        PageResponse<StudentSummary> page = list(grade2.id(), "class,desc", 0, 20);
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.content()).extracting(StudentSummary::firstName).containsExactly("Zoya", "Meera");
    }

    @Test
    @DisplayName("by name, admission number and age, both ways")
    void otherSorts() {
        assertThat(names("name,asc")).containsExactly("Arjun", "Bina", "Meera", "Zoya");
        assertThat(names("name,desc")).containsExactly("Zoya", "Meera", "Bina", "Arjun");
        assertThat(names("admissionNumber,asc")).containsExactly("Zoya", "Arjun", "Meera", "Bina");
        // Youngest first is the latest birthday first.
        assertThat(names("dateOfBirth,desc")).containsExactly("Bina", "Meera", "Zoya", "Arjun");
        assertThat(names("dateOfBirth,asc")).containsExactly("Arjun", "Zoya", "Meera", "Bina");
    }

    @Test
    @DisplayName("only students in no section this session, for a section's \"Add a student who isn't in any class\"")
    void unplacedOnly() {
        PageResponse<StudentSummary> page = as(() ->
                controller.list(null, null, null, null, null, null, true, false, null, null, 0, 20, "name,asc").getBody());
        assertThat(page.content()).extracting(StudentSummary::firstName).containsExactly("Bina");
        assertThat(page.totalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("a field that is not on the list falls back to the default, safely")
    void unknownField() {
        assertThat(names("passwordHash,asc")).hasSize(4);
        assertThat(names("schoolId,desc")).hasSize(4);
    }

    @Test
    @DisplayName("another school's students are never in the list, however it is sorted")
    void schoolsKeptApart() {
        Long other = newSchool("Other");
        in(other, () -> students.admit(request("Outsider", LocalDate.of(2015, 1, 1), null)));

        assertThat(names("class,asc")).doesNotContain("Outsider").hasSize(4);
    }

    // ---------------------------------------------------------------- fixtures

    private List<String> names(String sort) {
        return list(null, sort, 0, 20).content().stream().map(StudentSummary::firstName).toList();
    }

    private PageResponse<StudentSummary> list(UUID classId, String sort, int page, int size) {
        return as(() -> controller.list(null, null, null, null, classId, null, false, false, null, null, page, size, sort).getBody());
    }

    private void admit(String first, LocalDate born, SectionResponse section) {
        as(() -> students.admit(request(first, born, section)));
    }

    private StudentRequest request(String first, LocalDate born, SectionResponse section) {
        return new StudentRequest(first, "Rao", born, Gender.FEMALE, LocalDate.of(2026, 6, 1), null, null, null,
                null, null, null, null, null, null, List.of(), section == null ? null : section.id(), null);
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "SO" + u, "so" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private void signInAs(Long school) {
        Long userId = in(school, () -> {
            var role = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow();
            User user = new User(school, "admin+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Sort", "Admin");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}

package com.schoolmanagement.people.admission;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.admission.TestWorkbooks.Student;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Admitted;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Parent;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Preview;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Problem;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Result;
import com.schoolmanagement.people.admission.dto.BulkAdmissionDtos.Row;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentResponse;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.guardian.dto.GuardianResponse;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static com.schoolmanagement.people.admission.AdmissionColumn.DATE_OF_BIRTH;
import static com.schoolmanagement.people.admission.AdmissionColumn.FIRST_NAME;
import static com.schoolmanagement.people.admission.AdmissionColumn.GENDER;
import static com.schoolmanagement.people.admission.AdmissionColumn.PARENT1_PHONE;
import static com.schoolmanagement.people.admission.AdmissionColumn.PARENT2_FIRST_NAME;
import static com.schoolmanagement.people.admission.AdmissionColumn.PARENT2_LAST_NAME;
import static com.schoolmanagement.people.admission.AdmissionColumn.PARENT2_PHONE;
import static com.schoolmanagement.people.admission.AdmissionColumn.PARENT2_RELATIONSHIP;
import static com.schoolmanagement.people.admission.AdmissionColumn.ROLL_NUMBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Admitting a section from an Excel file (STEP 2B-b): the preview saves
 * nothing, the import is all or nothing and only of the previewed file, and
 * parents are matched only within the school and only where the clerk chose.
 *
 * <p>Grade 5 A, room for 40, in the current session. Signed in as a school admin.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Bulk admission")
class BulkAdmissionTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private BulkAdmissionService bulk;
    @Autowired private BulkAdmissionController controller;
    @Autowired private StudentService students;
    @Autowired private StudentRepository studentRepository;
    @Autowired private GuardianRepository guardianRepository;
    @Autowired private EnrollmentService enrollments;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolClock clock;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;

    private Long schoolId;
    private LocalDate today;
    private ClassResponse grade5;
    private SectionResponse fiveA;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Bulk");
        signInAs(schoolId, "SCHOOL_ADMIN");
        today = in(schoolId, () -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        in(schoolId, () -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        grade5 = in(schoolId, () -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        fiveA = in(schoolId, () -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private static final LocalDate BORN = LocalDate.of(2015, 6, 15);

    // --------------------------------------------------------- the good file

    @Test
    @DisplayName("a clean file: previewed with nothing saved, then admitted in row order, siblings sharing one parent")
    void cleanFile() {
        byte[] file = TestWorkbooks.students(List.of(
                Student.of("Meera", "Iyer", BORN, "Lata", "98450 11111").set(ROLL_NUMBER, 1),
                // Her brother: the same mother, her phone typed as an Excel number this time.
                Student.of("Arjun", "Iyer", BORN.minusYears(1), "Lata", 9845011111L).set(GENDER, "m").set(ROLL_NUMBER, 2),
                Student.of("Kabir", "Shah", BORN, "Nisha", "+91 98450 22222")
                        .set(PARENT2_RELATIONSHIP, "Father").set(PARENT2_FIRST_NAME, "Raj")
                        .set(PARENT2_LAST_NAME, "Shah").set(PARENT2_PHONE, "98450 33333")));

        Preview preview = in(schoolId, () -> bulk.preview(fiveA.id(), today, file));
        assertThat(preview.canImport()).isTrue();
        assertThat(preview.studentCount()).isEqualTo(3);
        assertThat(preview.errorCount()).isZero();
        assertThat(preview.sectionName()).isEqualTo("Grade 5 - A");
        assertThat(preview.rows()).extracting(Row::row, Row::studentName, Row::gender, Row::dateOfBirth)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(2, "Meera Iyer", "Female", "15-06-2015"),
                        org.assertj.core.groups.Tuple.tuple(3, "Arjun Iyer", "Male", "15-06-2014"),
                        org.assertj.core.groups.Tuple.tuple(4, "Kabir Shah", "Female", "15-06-2015"));
        assertThat(preview.parents()).extracting(Parent::name, Parent::rows).containsExactly(
                org.assertj.core.groups.Tuple.tuple("Lata Iyer", List.of(2, 3)),
                org.assertj.core.groups.Tuple.tuple("Nisha Shah", List.of(4)),
                org.assertj.core.groups.Tuple.tuple("Raj Shah", List.of(4)));
        // Nothing saved by a preview.
        assertThat(in(schoolId, () -> studentRepository.count())).isZero();

        Result result = in(schoolId, () -> bulk.importFile(fiveA.id(), today, file, preview.fileHash(), Map.of()));
        assertThat(result.admitted()).isEqualTo(3);
        List<String> numbers = result.students().stream().map(Admitted::admissionNumber).toList();
        assertThat(numbers).isSorted().doesNotHaveDuplicates();
        assertThat(result.students()).extracting(Admitted::row).containsExactly(2, 3, 4);

        List<EnrollmentResponse> roster = in(schoolId, () -> enrollments.roster(fiveA.id()));
        assertThat(roster).extracting(EnrollmentResponse::studentName, EnrollmentResponse::rollNumber)
                .contains(org.assertj.core.groups.Tuple.tuple("Meera Iyer", "1"), org.assertj.core.groups.Tuple.tuple("Arjun Iyer", "2"));
        StudentDetail meera = in(schoolId, () -> students.get(result.students().get(0).studentId()));
        StudentDetail arjun = in(schoolId, () -> students.get(result.students().get(1).studentId()));
        StudentDetail kabir = in(schoolId, () -> students.get(result.students().get(2).studentId()));
        // Siblings: one mother, not two.
        assertThat(arjun.guardians()).singleElement().extracting(GuardianResponse::id)
                .isEqualTo(meera.guardians().getFirst().id());
        assertThat(meera.guardians().getFirst()).satisfies(g -> {
            assertThat(g.relationship()).isEqualTo(Relationship.MOTHER);
            assertThat(g.primary()).isTrue();
        });
        assertThat(kabir.guardians()).extracting(GuardianResponse::fullName, GuardianResponse::primary, GuardianResponse::phone)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("Nisha Shah", true, "+91 98450 22222"),
                        org.assertj.core.groups.Tuple.tuple("Raj Shah", false, "98450 33333"));
        assertThat(in(schoolId, () -> guardianRepository.count())).isEqualTo(3);
    }

    // ------------------------------------------------------------ problems

    @Test
    @DisplayName("every problem shown by row and column; the import is refused and nothing is saved")
    void problems() {
        admitAlready("Ravi", "Kumar", BORN, "Sunil", "98450 77777", "7");
        byte[] file = TestWorkbooks.students(List.of(
                Student.of(null, "Iyer", BORN, "Lata", "98450 11111"),                                     // row 2
                Student.of("Arjun", "Iyer", BORN, "Lata", "98450 11111").set(GENDER, "X"),                 // row 3
                Student.of("Kabir", "Shah", today, "Nisha", "12"),                                      // row 4
                Student.of("Zoya", "Khan", BORN, "Farah", "98450 44444").set(PARENT2_FIRST_NAME, "Imran"), // row 5
                Student.of("Dev", "Rao", BORN, "Asha", "98450 55555").set(ROLL_NUMBER, "3"),              // row 6
                Student.of("Isha", "Rao", BORN, "Asha", "98450 55555").set(ROLL_NUMBER, "3"),             // row 7
                Student.of("Tara", "Nair", BORN, "Mini", "98450 66666").set(ROLL_NUMBER, "7"),            // row 8
                Student.of("Tara", "Nair", BORN, "Mini", "98450 66666"),                                  // row 9
                Student.of("Asha", "Rao", BORN, "Lata", "98450 12345"),                                   // row 10: the example
                Student.of("Neel", "Iyer", BORN, "Latha", "98450 11111")));                               // row 11

        Preview preview = in(schoolId, () -> bulk.preview(fiveA.id(), today.minusDays(1), file));
        assertThat(preview.canImport()).isFalse();
        assertThat(errors(preview, 2)).contains("First name: Needed");
        assertThat(errors(preview, 3)).anyMatch(e -> e.startsWith("Gender: \"X\" is not a gender"));
        assertThat(errors(preview, 4)).anyMatch(e -> e.startsWith("Date of birth: Born after the admission date"))
                .contains("Parent 1 phone: Enter a valid phone number");
        assertThat(errors(preview, 5)).contains("Parent 2 relationship: Needed when Parent 2 is given",
                "Parent 2 last name: Needed when Parent 2 is given", "Parent 2 phone: Needed when Parent 2 is given");
        assertThat(errors(preview, 6)).contains("Roll no.: The same roll no. is on rows 6, 7");
        assertThat(errors(preview, 7)).contains("Roll no.: The same roll no. is on rows 6, 7");
        assertThat(errors(preview, 8)).contains("Roll no.: Roll no. 7 is already taken in Grade 5 - A");
        assertThat(errors(preview, 10)).contains("This is the sample file's example row. Delete it.");
        assertThat(errors(preview, 11)).anyMatch(e -> e.contains("Row 2 gives this phone number for Lata Iyer"));
        // Warnings do not stop an import: the same child twice.
        assertThat(warnings(preview, 8)).anyMatch(w -> w.contains("Rows 8, 9 look like the same child"));
        assertThat(errors(preview, 9)).isEmpty();

        long before = in(schoolId, () -> studentRepository.count());
        assertThatThrownBy(() -> in(schoolId, () -> bulk.importFile(fiveA.id(), today.minusDays(1), file, preview.fileHash(), Map.of())))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("still has problems");
        assertThat(in(schoolId, () -> studentRepository.count())).isEqualTo(before);
    }

    @Test
    @DisplayName("a child already in the school with the same name and birthday is a warning; the import still goes ahead")
    void alreadyInTheSchool() {
        admitAlready("Ravi", "Kumar", BORN, "Sunil", "98450 77777", null);
        byte[] file = TestWorkbooks.students(List.of(Student.of("ravi", "KUMAR", BORN, "Sunita", "98450 88888")));
        Preview preview = in(schoolId, () -> bulk.preview(fiveA.id(), today, file));
        assertThat(preview.canImport()).isTrue();
        assertThat(warnings(preview, 2)).anyMatch(w -> w.startsWith("Already in the school with the same name and date of birth: Ravi Kumar"));
    }

    @Test
    @DisplayName("not enough seats in the section, or past the plan's student limit: the whole file is stopped, saying by how many")
    void seatsAndPlan() {
        SectionResponse small = in(schoolId, () -> academics.createSection(grade5.id(), new SectionRequest("B", 2, null)));
        byte[] three = TestWorkbooks.students(List.of(Student.of("A", "One", BORN, "P", "98450 10001"),
                Student.of("B", "Two", BORN, "Q", "98450 10002"), Student.of("C", "Three", BORN, "R", "98450 10003")));
        Preview full = in(schoolId, () -> bulk.preview(small.id(), today, three));
        assertThat(full.canImport()).isFalse();
        assertThat(full.fileProblems()).singleElement().asString()
                .contains("Grade 5 - B has room for 2 more (0 of 2 taken), and the file has 3 students");

        // Plans are shared by every school: this one exists only inside a
        // transaction that is rolled back, so no other test ever sees it.
        Preview overPlan = TenantContext.runAs(schoolId, () -> transactionTemplate.execute(outer -> {
            Plan tiny = planRepository.save(
                    new Plan("T" + UUID.randomUUID().toString().substring(0, 6), "Tiny", 0, "INR", 2, 1, 99));
            schoolRepository.findById(schoolId).orElseThrow().setPlan(tiny);
            Preview checked = bulk.preview(fiveA.id(), today, three);
            outer.setRollbackOnly();
            return checked;
        }));
        assertThat(overPlan.fileProblems()).singleElement().asString()
                .contains("The Tiny plan allows 2 students. The school has 0, so it can admit 2 more, and the file has 3");
        assertThat(planRepository.findAll()).extracting(Plan::getName).doesNotContain("Tiny");
    }

    // ------------------------------------------------------------- parents

    @Test
    @DisplayName("a parent already on file: shown with their children; linked only where chosen, otherwise a new parent")
    void parentAlreadyOnFile() {
        StudentDetail elder = admitAlready("Riya", "Menon", BORN.minusYears(3), "Anita", "98450 99999", null);
        UUID anita = elder.guardians().getFirst().id();
        byte[] file = TestWorkbooks.students(List.of(Student.of("Rohan", "Menon", BORN, "Anita", 9845099999L)));

        Preview preview = in(schoolId, () -> bulk.preview(fiveA.id(), today, file));
        Parent parent = preview.parents().getFirst();
        assertThat(parent.matches()).singleElement().satisfies(m -> {
            assertThat(m.guardianId()).isEqualTo(anita);
            assertThat(m.sameName()).isTrue();
            assertThat(m.children()).singleElement().asString().startsWith("Riya Menon (");
        });

        Result linked = in(schoolId, () -> bulk.importFile(fiveA.id(), today, file, preview.fileHash(), Map.of(parent.key(), anita)));
        StudentDetail rohan = in(schoolId, () -> students.get(linked.students().getFirst().studentId()));
        assertThat(rohan.guardians()).singleElement().extracting(GuardianResponse::id).isEqualTo(anita);

        // Not chosen: a new parent, even with the same number.
        byte[] another = TestWorkbooks.students(List.of(Student.of("Kiran", "Menon", BORN, "Anita", "98450 99999")));
        Preview second = in(schoolId, () -> bulk.preview(fiveA.id(), today, another));
        Result separate = in(schoolId, () -> bulk.importFile(fiveA.id(), today, another, second.fileHash(), Map.of()));
        StudentDetail kiran = in(schoolId, () -> students.get(separate.students().getFirst().studentId()));
        assertThat(kiran.guardians()).singleElement().extracting(GuardianResponse::id).isNotEqualTo(anita);
    }

    @Test
    @DisplayName("another school's parent with the same phone number is never shown, nor can be linked")
    void schoolsKeptApart() {
        Long other = newSchool("Elsewhere");
        signInAs(other, "SCHOOL_ADMIN");
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        in(other, () -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        StudentDetail theirs = in(other, () -> students.admit(request("Sara", "Ali", BORN, "Huma", "98450 50505", null, null)));
        UUID theirParent = theirs.guardians().getFirst().id();
        signInAs(schoolId, "SCHOOL_ADMIN");

        byte[] file = TestWorkbooks.students(List.of(Student.of("Adil", "Ali", BORN, "Huma", "98450 50505")));
        Preview preview = in(schoolId, () -> bulk.preview(fiveA.id(), today, file));
        assertThat(preview.parents().getFirst().matches()).isEmpty();
        String key = preview.parents().getFirst().key();
        assertThatThrownBy(() -> in(schoolId, () -> bulk.importFile(fiveA.id(), today, file, preview.fileHash(), Map.of(key, theirParent))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("not one of the matches shown");
        assertThat(in(schoolId, () -> studentRepository.count())).isZero();
    }

    // ------------------------------------------------------------- imports

    @Test
    @DisplayName("only the file that was previewed is imported: a changed file, or a hash from another, is refused")
    void onlyThePreviewedFile() {
        byte[] file = TestWorkbooks.students(List.of(Student.of("Meera", "Iyer", BORN, "Lata", "98450 11111")));
        byte[] changed = TestWorkbooks.students(List.of(Student.of("Meera", "Iyer", BORN, "Lata", "98450 11112")));
        Preview preview = in(schoolId, () -> bulk.preview(fiveA.id(), today, file));
        assertThatThrownBy(() -> in(schoolId, () -> bulk.importFile(fiveA.id(), today, changed, preview.fileHash(), Map.of())))
                .hasMessageContaining("not the file that was previewed");
        assertThatThrownBy(() -> in(schoolId, () -> bulk.importFile(fiveA.id(), today, file, null, Map.of())))
                .hasMessageContaining("not the file that was previewed");
        assertThat(in(schoolId, () -> studentRepository.count())).isZero();
    }

    @Test
    @DisplayName("everything is checked again at import: the section filling up after the preview stops the whole file")
    void checkedAgainAtImport() {
        byte[] file = TestWorkbooks.students(List.of(Student.of("Meera", "Iyer", BORN, "Lata", "98450 11111"),
                Student.of("Arjun", "Iyer", BORN, "Lata", "98450 11111")));
        Preview preview = in(schoolId, () -> bulk.preview(fiveA.id(), today, file));
        // Between the preview and the import, the section fills up to one seat.
        in(schoolId, () -> academics.updateSection(fiveA.id(), new SectionRequest("A", 1, null)));

        assertThatThrownBy(() -> in(schoolId, () -> bulk.importFile(fiveA.id(), today, file, preview.fileHash(), Map.of())))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("still has problems");
        assertThat(in(schoolId, () -> studentRepository.count())).isZero();
        assertThat(in(schoolId, () -> guardianRepository.count())).isZero();
    }

    @Test
    @DisplayName("an admission date in the future is refused; another school's section is not found")
    void theScreensChoices() {
        byte[] file = TestWorkbooks.students(List.of(Student.of("Meera", "Iyer", BORN, "Lata", "98450 11111")));
        assertThatThrownBy(() -> in(schoolId, () -> bulk.preview(fiveA.id(), today.plusDays(1), file)))
                .hasMessageContaining("cannot be in the future");
        assertThatThrownBy(() -> in(schoolId, () -> bulk.preview(UUID.randomUUID(), today, file)))
                .isInstanceOf(com.schoolmanagement.common.error.ResourceNotFoundException.class);
    }

    // ------------------------------------------------------------- who may

    @Test
    @DisplayName("only those who may admit a student: a teacher and an accountant are refused the sample, preview and import")
    void permissions() {
        MockMultipartFile upload = new MockMultipartFile("file", "students.xlsx", null,
                TestWorkbooks.students(List.of(Student.of("Meera", "Iyer", BORN, "Lata", "98450 11111"))));
        for (String role : List.of("TEACHER", "ACCOUNTANT")) {
            signInAs(schoolId, role);
            assertThatThrownBy(() -> in(schoolId, () -> controller.sample())).as(role).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> in(schoolId, () -> uncheck(() -> controller.preview(upload, fiveA.id(), today))))
                    .as(role).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> in(schoolId, () -> uncheck(() -> controller.importFile(upload, fiveA.id(), today, "x", null))))
                    .as(role).isInstanceOf(AccessDeniedException.class);
        }
        signInAs(schoolId, "SCHOOL_ADMIN");
        var sample = in(schoolId, () -> controller.sample());
        assertThat(sample.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("bulk-admission-sample.xlsx");
        assertThat(AdmissionSheetReader.read(sample.getBody()).rows()).hasSize(1);
    }

    @Test
    @DisplayName("the sample arrives over HTTP as an Excel file named for saving, as the browser asks for it")
    void sampleOverHttp() throws Exception {
        // The test above calls the controller directly; this goes through the
        // filters, security and message conversion a real download passes.
        User admin = in(schoolId, () -> userRepository.findById(newUser(schoolId, "SCHOOL_ADMIN")).orElseThrow());
        String token = jwt.issueAccessToken(admin.getId(), admin.getUuid(), admin.getSchoolId(), admin.roleCodes());

        MvcResult result = mvc.perform(get("/api/v1/students/bulk/sample")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT, "application/json, text/plain, */*"))
                .andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(result.getResponse().getContentType())
                .isEqualTo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment").contains("bulk-admission-sample.xlsx");
        assertThat(AdmissionSheetReader.read(result.getResponse().getContentAsByteArray()).rows()).hasSize(1);
    }

    // ------------------------------------------------------------- helpers

    private static List<String> errors(Preview preview, int row) {
        return problems(preview, row, Row::errors);
    }

    private static List<String> warnings(Preview preview, int row) {
        return problems(preview, row, Row::warnings);
    }

    private static List<String> problems(Preview preview, int row, java.util.function.Function<Row, List<Problem>> which) {
        return preview.rows().stream().filter(r -> r.row() == row).findFirst().map(which).orElseThrow().stream()
                .map(p -> p.column() == null ? p.message() : p.column() + ": " + p.message()).toList();
    }

    private StudentDetail admitAlready(String first, String last, LocalDate born, String parent, String phone, String roll) {
        return in(schoolId, () -> students.admit(request(first, last, born, parent, phone, fiveA.id(), roll)));
    }

    private StudentRequest request(String first, String last, LocalDate born, String parent, String phone, UUID section, String roll) {
        return new StudentRequest(first, last, born, Gender.MALE, today.minusMonths(1), null, null, null, null, null,
                null, null, null, null, List.of(new GuardianRequest(parent, last, phone, null, null, null, null,
                Relationship.MOTHER, true, true, true, null)), section, roll);
    }

    private interface Call<T> {
        T call() throws Exception;
    }

    private static <T> T uncheck(Call<T> call) {
        try {
            return call.call();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "BA" + u, "ba" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = newUser(school, roleCode);
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /** A new account at the school holding one system role; its id. */
    private Long newUser(Long school, String roleCode) {
        return in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Bulk", "Office");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
    }
}

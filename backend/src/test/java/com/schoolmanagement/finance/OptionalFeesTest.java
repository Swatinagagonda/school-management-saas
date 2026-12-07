package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.OptionalFeeTakers;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Optional fees (owner, 2026-12-07; V78): only the students who take transport are billed it, at the class fee
 * list's amount; everyone else is billed exactly as before; taken off, the next bills leave it out.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Optional fees")
class OptionalFeesTest {

    @Autowired private OptionalFeeService optional;
    @Autowired private FeeSetupService setup;
    @Autowired private InvoiceService invoices;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private MockMvc mvc;

    private static final LocalDate START = LocalDate.of(2026, 4, 1);

    private Long schoolId;
    private SectionResponse section;
    private FeeHeadResponse tuition;
    private FeeHeadResponse transport;

    @BeforeEach
    void setUp() {
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("2026-27", START, LocalDate.of(2027, 3, 31), true)));
        ClassResponse grade = as(() -> academics.createClass(new ClassRequest("Grade 4", 4, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        tuition = as(() -> setup.createHead(new FeeHeadRequest("Tuition", "TUITION", FeeHeadType.RECURRING, null, false, 0)));
        transport = as(() -> setup.createHead(new FeeHeadRequest("Transport", "TRANSPORT", FeeHeadType.OPTIONAL, null, false, 0)));
        as(() -> setup.createStructure(new FeeStructureRequest("Grade 4 fees", grade.id(), null, List.of(
                new FeeStructureItemRequest(tuition.id(), new BigDecimal("2000.00"), FeeFrequency.MONTHLY, 10),
                new FeeStructureItemRequest(transport.id(), new BigDecimal("850.00"), FeeFrequency.MONTHLY, 10)))));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("only the student who takes transport is billed it; everyone else exactly as before")
    void onlyTakers() {
        StudentDetail ravi = enrolled("Ravi");
        StudentDetail priya = enrolled("Priya");
        assertThat(as(() -> optional.add(transport.id(), List.of(ravi.id())))).isEqualTo(1);

        generate("2026-04");
        assertThat(net(ravi, "2026-04")).isEqualByComparingTo("2850.00");
        assertThat(net(priya, "2026-04")).isEqualByComparingTo("2000.00");

        OptionalFeeTakers takers = as(() -> optional.takers(transport.id()));
        assertThat(takers.onClassFeeLists()).isEqualTo(1);
        assertThat(takers.takers()).extracting(OptionalFeeTakers.Taker::name).containsExactly("Ravi Pupil");
        assertThat(as(() -> optional.counts())).containsEntry(transport.id(), 1L);
    }

    @Test
    @DisplayName("added twice is once; taken off, the next month's bill leaves it out and the earlier bill keeps it")
    void onceAndRemoval() {
        StudentDetail ravi = enrolled("Ravi");
        as(() -> optional.add(transport.id(), List.of(ravi.id())));
        assertThat(as(() -> optional.add(transport.id(), List.of(ravi.id())))).isZero();
        generate("2026-04");
        as(() -> {
            optional.remove(transport.id(), ravi.id());
            return null;
        });
        generate("2026-05");
        assertThat(net(ravi, "2026-04")).isEqualByComparingTo("2850.00");
        assertThat(net(ravi, "2026-05")).isEqualByComparingTo("2000.00");
    }

    @Test
    @DisplayName("nobody takes it: the run bills exactly what it billed before optional fees had a list")
    void unchangedWithoutChoices() {
        StudentDetail a = enrolled("Asha");
        StudentDetail b = enrolled("Bala");
        var run = generate("2026-04");
        assertThat(run.generated()).isEqualTo(2);
        assertThat(net(a, "2026-04")).isEqualByComparingTo("2000.00");
        assertThat(net(b, "2026-04")).isEqualByComparingTo("2000.00");
    }

    @Test
    @DisplayName("a new student's first bill includes transport when they take it")
    void firstBill() {
        StudentDetail ravi = enrolled("Ravi");
        as(() -> optional.add(transport.id(), List.of(ravi.id())));
        assertThat(as(() -> invoices.firstBillPreview(ravi.id())).lines())
                .extracting(l -> l.name()).contains("Transport");
    }

    @Test
    @DisplayName("only an optional fee has a list of who takes it")
    void onlyOptional() {
        StudentDetail ravi = enrolled("Ravi");
        assertThatThrownBy(() -> as(() -> optional.add(tuition.id(), List.of(ravi.id()))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("only optional fees");
    }

    @Test
    @DisplayName("the school wall: another school sees none of this school's takers and cannot add its students")
    void schoolWall() {
        StudentDetail ravi = enrolled("Ravi");
        as(() -> optional.add(transport.id(), List.of(ravi.id())));
        Long mine = schoolId;
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("2026-27", START, LocalDate.of(2027, 3, 31), true)));
        assertThatThrownBy(() -> as(() -> optional.takers(transport.id()))).isInstanceOf(ResourceNotFoundException.class);
        FeeHeadResponse theirs = as(() -> setup.createHead(new FeeHeadRequest("Bus", "BUS", FeeHeadType.OPTIONAL, null, false, 0)));
        assertThatThrownBy(() -> as(() -> optional.add(theirs.id(), List.of(ravi.id())))).isInstanceOf(ResourceNotFoundException.class);
        assertThat(as(() -> optional.counts())).isEmpty();
        schoolId = mine;
        assertThat(as(() -> optional.takers(transport.id())).takers()).hasSize(1);
    }

    @Test
    @DisplayName("over the wire: whoever sees fees reads the list; only Fee setup changes it")
    void whoMay() throws Exception {
        StudentDetail ravi = enrolled("Ravi");
        String body = "{\"studentIds\":[\"" + ravi.id() + "\"]}";
        String path = "/api/v1/fees/optional/" + transport.id();
        mvc.perform(post(path + "/students").header("Authorization", token("TEACHER"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/students").header("Authorization", token("ACCOUNTANT"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(get(path).header("Authorization", token("ACCOUNTANT"))).andExpect(status().isOk());
    }

    // =====================================================================

    private BigDecimal net(StudentDetail student, String period) {
        InvoiceSummary bill = as(() -> invoices.forStudent(student.id())).stream()
                .filter(b -> b.billingPeriod().equals(period)).findFirst().orElseThrow();
        InvoiceResponse full = as(() -> invoices.get(bill.id()));
        return new BigDecimal(full.netAmount());
    }

    private com.schoolmanagement.finance.dto.GenerateInvoicesResponse generate(String period) {
        return as(() -> invoices.generate(new GenerateInvoicesRequest(period, LocalDate.parse(period + "-01"), null, null)));
    }

    private StudentDetail enrolled(String first) {
        StudentDetail admitted = as(() -> students.admit(new StudentRequest(first, "Pupil", LocalDate.of(2017, 1, 1),
                Gender.OTHER, START, null, null, null, null, null, null, null, null, null, List.of(), null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    private String token(String roleCode) {
        User user = as(() -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User created = new User(schoolId, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Test", "User");
            created.addRole(role);
            return userRepository.save(created);
        });
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private Long newSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Optional " + u, "OP" + u, "op" + u, premium)).getId();
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }
}

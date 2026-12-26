package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.FirstBillPreview;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesResponse;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Admission step Fees (owner, 2026-12-07): a new student's first bill from the class's fee list, an admission
 * fee included even mid-year, never twice, discounts applied; the monthly run unchanged for everyone else.
 *
 * <p>The school year is built around today (the school clock is not fixed in tests): it began eight months ago,
 * so this month is mid-year.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Admission: the first fee bill")
class AdmissionFirstBillTest {

    @Autowired private FeeSetupService setup;
    @Autowired private InvoiceService invoices;
    @Autowired private PaymentService payments;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private SchoolClock clock;
    @Autowired private MockMvc mvc;
    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;

    private Long schoolId;
    private SectionResponse section;
    private FeeHeadResponse tuition;
    private FeeHeadResponse admission;
    private YearMonth thisMonth;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        schoolId = newSchool();
        today = as(() -> clock.today());
        thisMonth = YearMonth.from(today);
        LocalDate start = thisMonth.minusMonths(8).atDay(1);
        as(() -> sessionRepository.save(new AcademicSession("This year", start, start.plusYears(1).minusDays(1), true)));
        ClassResponse grade = as(() -> academics.createClass(new ClassRequest("Grade 3", 3, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        tuition = head("Tuition", "TUITION", FeeHeadType.RECURRING);
        admission = head("Admission fee", "ADMISSION", FeeHeadType.ONE_TIME);
        FeeHeadResponse trip = head("School trip", "TRIP", FeeHeadType.OPTIONAL);
        as(() -> setup.createStructure(new FeeStructureRequest("Grade 3 fees", grade.id(), null, List.of(
                new FeeStructureItemRequest(tuition.id(), new BigDecimal("2500.00"), FeeFrequency.MONTHLY, 10),
                new FeeStructureItemRequest(admission.id(), new BigDecimal("10000.00"), FeeFrequency.ONE_TIME, 10),
                new FeeStructureItemRequest(trip.id(), new BigDecimal("800.00"), FeeFrequency.MONTHLY, 10)))));
        signIn(user("ACCOUNTANT"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("mid-year: this month's tuition and the admission fee, once; an optional trip is not billed")
    void midYearFirstBill() {
        StudentDetail asha = enrolled("Asha");
        FirstBillPreview preview = as(() -> invoices.firstBillPreview(asha.id()));
        assertThat(preview.billingPeriod()).isEqualTo(thisMonth.toString());
        assertThat(preview.lines()).extracting(FirstBillPreview.Line::name).containsExactlyInAnyOrder("Tuition", "Admission fee");
        assertThat(preview.lines()).filteredOn(FirstBillPreview.Line::oneTime).extracting(FirstBillPreview.Line::name)
                .containsExactly("Admission fee");
        assertThat(preview.netAmount()).isEqualTo("12500.00");
        assertThat(preview.existing()).isNull();

        InvoiceResponse bill = as(() -> invoices.billFirst(asha.id()));
        assertThat(new BigDecimal(bill.netAmount())).isEqualByComparingTo("12500.00");
        assertThat(as(() -> invoices.firstBillPreview(asha.id())).existing().invoiceNumber()).isEqualTo(bill.invoiceNumber());
    }

    @Test
    @DisplayName("never twice: a second first bill is refused, and the monthly run skips this month for the student")
    void neverTwice() {
        StudentDetail ravi = enrolled("Ravi");
        as(() -> invoices.billFirst(ravi.id()));
        assertThatThrownBy(() -> as(() -> invoices.billFirst(ravi.id())))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("already has a fee bill");

        GenerateInvoicesResponse run = generate(thisMonth);
        assertThat(run.skippedAlreadyInvoiced()).isEqualTo(1);
        assertThat(run.generated()).isZero();
        assertThat(as(() -> invoices.forStudent(ravi.id()))).hasSize(1);

        // Next month: tuition only; the admission fee is not billed again.
        generate(thisMonth.plusMonths(1));
        List<InvoiceSummary> bills = as(() -> invoices.forStudent(ravi.id()));
        InvoiceSummary next = bills.stream().filter(b -> b.billingPeriod().equals(thisMonth.plusMonths(1).toString())).findFirst().orElseThrow();
        assertThat(new BigDecimal(next.netAmount())).isEqualByComparingTo("2500.00");
    }

    @Test
    @DisplayName("the monthly run is unchanged: mid-year it bills tuition only, never the one-time admission fee")
    void monthlyRunUnchanged() {
        StudentDetail old = enrolled("Meena");
        GenerateInvoicesResponse run = generate(thisMonth);
        assertThat(run.generated()).isEqualTo(1);
        InvoiceSummary bill = as(() -> invoices.forStudent(old.id())).getFirst();
        assertThat(new BigDecimal(bill.netAmount())).isEqualByComparingTo("2500.00");
        // Billed by the run already: the admission step shows that bill and makes nothing.
        assertThat(as(() -> invoices.firstBillPreview(old.id())).existing()).isNotNull();
    }

    @Test
    @DisplayName("a discount given at admission is applied to the first bill, line by line, in exact money")
    void discountApplied() {
        StudentDetail kiran = enrolled("Kiran");
        as(() -> setup.grantConcession(new ConcessionRequest(kiran.id(), admission.id(), ConcessionType.PERCENTAGE,
                new BigDecimal("33.33"), "Sibling", today, null, null)));
        FirstBillPreview preview = as(() -> invoices.firstBillPreview(kiran.id()));
        assertThat(preview.discountAmount()).isEqualTo("3333.00");
        InvoiceResponse bill = as(() -> invoices.billFirst(kiran.id()));
        assertThat(new BigDecimal(bill.discountAmount())).isEqualByComparingTo("3333.00");
        assertThat(new BigDecimal(bill.netAmount())).isEqualByComparingTo("9167.00");
    }

    @Test
    @DisplayName("collecting the admission fee now settles the new bill and gives a receipt")
    void collectNow() {
        StudentDetail nila = enrolled("Nila");
        as(() -> invoices.billFirst(nila.id()));
        PaymentResponse paid = as(() -> payments.record(new RecordPaymentRequest(nila.id(), new BigDecimal("12500.00"),
                PaymentMethod.CASH, null, null, null, List.of())));
        assertThat(paid.receiptNumber()).isNotBlank();
        assertThat(as(() -> invoices.forStudent(nila.id())).getFirst().status()).isEqualTo(InvoiceStatus.PAID);
    }

    @Test
    @DisplayName("not in a class yet, or a class without a fee list: a plain reason, no bill")
    void plainReasons() {
        StudentDetail unplaced = as(() -> students.admit(request("Unplaced")));
        assertThatThrownBy(() -> as(() -> invoices.firstBillPreview(unplaced.id())))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("not in a class");

        ClassResponse other = as(() -> academics.createClass(new ClassRequest("Grade 4", 4, null)));
        SectionResponse otherSection = as(() -> academics.createSection(other.id(), new SectionRequest("A", 40, null)));
        StudentDetail noList = as(() -> students.admit(request("NoList")));
        as(() -> enrollments.enrol(new EnrollmentRequest(noList.id(), otherSection.id(), null, null)));
        assertThatThrownBy(() -> as(() -> invoices.billFirst(noList.id())))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("no fee list");
    }

    @Test
    @DisplayName("the school wall: another school cannot read or bill this school's student")
    void schoolWall() {
        StudentDetail asha = enrolled("Asha");
        Long mine = schoolId;
        schoolId = newSchool();
        as(() -> sessionRepository.save(new AcademicSession("Theirs", thisMonth.atDay(1), thisMonth.atDay(1).plusYears(1).minusDays(1), true)));
        assertThatThrownBy(() -> as(() -> invoices.firstBillPreview(asha.id()))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> as(() -> invoices.billFirst(asha.id()))).isInstanceOf(ResourceNotFoundException.class);
        schoolId = mine;
        assertThat(as(() -> invoices.forStudent(asha.id()))).isEmpty();
    }

    @Test
    @DisplayName("over the wire: whoever makes fee bills may; the office clerk, who only admits, is refused")
    void whoMay() throws Exception {
        StudentDetail asha = enrolled("Asha");
        String clerk = token(user("OFFICE_CLERK"));
        mvc.perform(get("/api/v1/fees/invoices/students/{id}/first-bill", asha.id()).header("Authorization", clerk))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/fees/invoices/students/{id}/first-bill", asha.id()).header("Authorization", clerk))
                .andExpect(status().isForbidden());
        String accountant = token(user("ACCOUNTANT"));
        mvc.perform(get("/api/v1/fees/invoices/students/{id}/first-bill", asha.id()).header("Authorization", accountant))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/fees/invoices/students/{id}/first-bill", asha.id()).header("Authorization", accountant))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("one admin does both (owner, 2026-12-07): with only Add students and Collect fees switched on, the admin makes the first bill")
    void collectFeesIsEnough() throws Exception {
        StudentDetail asha = enrolled("Asha");
        Long admin = user("SCHOOL_ADMIN");
        UUID adminId = as(() -> userRepository.findById(admin).orElseThrow().getUuid());
        as(() -> adminAccess.change(adminId, java.util.Set.of(com.schoolmanagement.iam.access.AdminFeature.ADMISSIONS,
                com.schoolmanagement.iam.access.AdminFeature.FEES_COLLECT), null));
        String token = token(admin);
        mvc.perform(get("/api/v1/fees/invoices/students/{id}/first-bill", asha.id()).header("Authorization", token))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/fees/invoices/students/{id}/first-bill", asha.id()).header("Authorization", token))
                .andExpect(status().isCreated());
        // Changing the fee list itself stays with Fee setup.
        mvc.perform(post("/api/v1/fees/invoices/generate").header("Authorization", token)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"billingPeriod\":\"%s\",\"issueDate\":\"%s\"}".formatted(thisMonth, today)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("the admission receipt gains a page: the first bill line by line, what was paid with the receipt number, the balance; a teacher sees no money")
    void admissionReceiptWithFees() throws Exception {
        StudentDetail asha = enrolled("Asha");
        as(() -> invoices.billFirst(asha.id()));
        PaymentResponse paid = as(() -> payments.record(new RecordPaymentRequest(asha.id(), new BigDecimal("10000.00"),
                PaymentMethod.CASH, null, null, null, List.of())));
        String path = "/api/v1/students/" + asha.id() + "/admission-receipt";

        Long admin = user("SCHOOL_ADMIN");
        as(() -> {
            adminAccess.grantEverything(admin);
            return null;
        });
        String text = pdfText(mvc.perform(get(path).header("Authorization", token(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertThat(text).contains("Admission receipt", "Fees at admission", "Tuition Rs 2,500.00",
                "Admission fee Rs 10,000.00", "Total Rs 12,500.00",
                "Paid Rs 10,000.00 · receipt " + paid.receiptNumber() + " · Cash", "Balance Rs 2,500.00");

        String teachers = pdfText(mvc.perform(get(path).header("Authorization", token(user("TEACHER"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertThat(teachers).contains("Admission receipt").doesNotContain("Fees at admission", "Rs ");
    }

    @Test
    @DisplayName("no bill made yet: the admission receipt is the one page it always was")
    void admissionReceiptWithoutBill() throws Exception {
        StudentDetail asha = enrolled("Asha");
        Long admin = user("SCHOOL_ADMIN");
        as(() -> {
            adminAccess.grantEverything(admin);
            return null;
        });
        byte[] pdf = mvc.perform(get("/api/v1/students/" + asha.id() + "/admission-receipt").header("Authorization", token(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
        }
        assertThat(pdfText(pdf)).doesNotContain("Fees at admission");
    }

    @Test
    @DisplayName("Fee setup's check (2026-12-07): the first month not billed means the once-a-year fees were never charged")
    void firstMonthCheck() {
        com.schoolmanagement.finance.dto.FirstMonthCheck before = as(() -> invoices.firstMonthCheck());
        assertThat(before.firstMonth()).isEqualTo(thisMonth.minusMonths(8).toString());
        assertThat(before.hasYearlyItems()).isTrue();
        assertThat(before.firstMonthPassed()).isTrue();
        assertThat(before.firstMonthBilled()).isFalse();

        // Admitted by the first month: a student who joined later is not billed for it (2026-12-26).
        StudentDetail asha = as(() -> students.admit(new StudentRequest("Asha", "Pupil", LocalDate.of(2018, 1, 1),
                Gender.OTHER, thisMonth.minusMonths(8).atDay(1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(asha.id(), section.id(), null, null)));
        generate(thisMonth.minusMonths(8));
        assertThat(as(() -> invoices.firstMonthCheck()).firstMonthBilled()).isTrue();
    }

    // =====================================================================

    private static String pdfText(byte[] pdf) throws java.io.IOException {
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(document).replaceAll("[ 	]+", " ");
        }
    }

    private Long newSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("First bill " + u, "FB" + u, "fb" + u, premium)).getId();
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private FeeHeadResponse head(String name, String code, FeeHeadType type) {
        return as(() -> setup.createHead(new FeeHeadRequest(name, code, type, null, false, 0)));
    }

    private StudentRequest request(String first) {
        return new StudentRequest(first, "Pupil", LocalDate.of(2018, 1, 1), Gender.OTHER,
                today, null, null, null, null, null,
                null, null, null, null, List.of(), null, null);
    }

    private StudentDetail enrolled(String first) {
        StudentDetail admitted = as(() -> students.admit(request(first)));
        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    private GenerateInvoicesResponse generate(YearMonth month) {
        return as(() -> invoices.generate(new GenerateInvoicesRequest(month.toString(), month.atDay(1), null, null)));
    }

    private Long user(String roleCode) {
        return as(() -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Test", "User");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
    }

    private void signIn(Long userId) {
        UserPrincipal p = UserPrincipal.from(as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
    }

    private String token(Long userId) {
        User user = as(() -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}

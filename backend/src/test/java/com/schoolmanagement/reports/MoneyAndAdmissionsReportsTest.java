package com.schoolmanagement.reports;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.ConcessionType;
import com.schoolmanagement.finance.ExpenseService;
import com.schoolmanagement.finance.FeeFrequency;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.FeeSetupService;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.LateFeeMode;
import com.schoolmanagement.finance.LateFeeService;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.ConcessionRequest;
import com.schoolmanagement.finance.dto.ExpenseRequest;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeSettingsRequest;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.dto.WaiveFineRequest;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.payroll.LoanService;
import com.schoolmanagement.payroll.PayrollService;
import com.schoolmanagement.payroll.dto.ApproveLoanRequest;
import com.schoolmanagement.payroll.dto.CreateLoanRequest;
import com.schoolmanagement.payroll.dto.LoanRepaymentRequest;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportTable;
import com.schoolmanagement.reports.dto.SummaryItem;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * STEP 2D-b's six reports, against one school whose figures are known.
 *
 * <p>Grade 5 pays 5,000 a month, due on the 10th; Ravi has a 10% concession.
 * Kiran (Grade 6) was admitted on 1 May, Asha on 10 June, Ravi on 1 July.
 * Asha pays June in full on the 15th; Ravi pays 2,000 on the 20th, is fined a
 * fixed 200 the same day and has it waived. Expenses: 1,200 for electricity
 * on 5 June, 300 for chalk on 2 July. Priya, a teacher on 30,000, has June's
 * slip drafted, borrows 6,000 handed over on 5 August and repays 1,000 by hand
 * on 20 August.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Expenses, paid invoices, discounts, salary, admissions and accounts summary")
class MoneyAndAdmissionsReportsTest {

    private static final LocalDate START = LocalDate.of(2026, 4, 1);

    @Autowired private ReportService reports;
    @Autowired private AcademicStructureService academics;
    @Autowired private StudentService students;
    @Autowired private StaffService staffService;
    @Autowired private FeeSetupService feeSetup;
    @Autowired private InvoiceService invoices;
    @Autowired private PaymentService payments;
    @Autowired private LateFeeService lateFees;
    @Autowired private ExpenseService expenses;
    @Autowired private LoanService loans;
    @Autowired private PayrollService payroll;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbc;

    private Long schoolId;
    private ClassResponse six;
    private StudentDetail ravi;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Rep");
        signInAs(schoolId, "SCHOOL_ADMIN");
        as(() -> sessionRepository.save(new AcademicSession("2026-2027", START, LocalDate.of(2027, 3, 31), true)));

        ClassResponse five = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        six = as(() -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
        SectionResponse fiveA = as(() -> academics.createSection(five.id(), new SectionRequest("A", 40, null)));
        SectionResponse sixA = as(() -> academics.createSection(six.id(), new SectionRequest("A", 40, null)));

        admit("Kiran", Gender.OTHER, LocalDate.of(2026, 5, 1), sixA, "+919845000003");
        StudentDetail asha = admit("Asha", Gender.FEMALE, LocalDate.of(2026, 6, 10), fiveA, "+919845000001");
        ravi = admit("Ravi", Gender.MALE, LocalDate.of(2026, 7, 1), fiveA, "+919845000002");

        var tuition = as(() -> feeSetup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("5000.00"), false, 0)));
        as(() -> feeSetup.createStructure(new FeeStructureRequest("Grade 5 fees", five.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("5000.00"), FeeFrequency.MONTHLY, 10)))));
        as(() -> feeSetup.grantConcession(new ConcessionRequest(
                ravi.id(), null, ConcessionType.PERCENTAGE, new BigDecimal("10"), "Sibling", START, null, null)));
        as(() -> invoices.generate(new GenerateInvoicesRequest("2026-06", LocalDate.of(2026, 6, 1), null, null)));

        pay(asha, "5000.00", LocalDate.of(2026, 6, 15));
        pay(ravi, "2000.00", LocalDate.of(2026, 6, 20));
        as(() -> lateFees.updateSettings(new FeeSettingsRequest(LateFeeMode.FIXED, new BigDecimal("200.00"), 0,
                null, null, null, null, null, null, null, null)));
        as(() -> invoices.refreshOverdueStatuses(LocalDate.of(2026, 6, 20)));
        as(() -> lateFees.waive(invoiceOf(ravi).id(), new WaiveFineRequest("Parent was in hospital")));

        spend("Utilities", "Electricity", "1200.00", LocalDate.of(2026, 6, 5));
        spend("Stationery", "Chalk", "300.00", LocalDate.of(2026, 7, 2));

        StaffDetail priya = as(() -> staffService.hire(new StaffRequest(
                "Priya", "Nair", Gender.FEMALE, "+919000000001", "Mathematics teacher", StaffType.TEACHING,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, new BigDecimal("30000.00"), null)));
        as(() -> payroll.generate("2026-06"));
        var loan = as(() -> loans.request(new CreateLoanRequest(priya.id(), new BigDecimal("6000"),
                new BigDecimal("3000"), null, "2026-09", "Medical expenses")));
        as(() -> loans.approve(loan.id(), new ApproveLoanRequest(LocalDate.of(2026, 8, 5), PaymentMethod.CASH, null)));
        as(() -> loans.repay(loan.id(), new LoanRepaymentRequest(new BigDecimal("1000"),
                LocalDate.of(2026, 8, 20), PaymentMethod.CASH, null)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("expenses: the register with who recorded each, and one category on its own")
    void expensesReport() {
        ReportTable all = run("expenses", Map.of("from", "2026-06-01", "to", "2026-07-31"));
        assertThat(all.rows()).containsExactly(
                List.of("2026-06-05", "Utilities", "Electricity", "-", "-", "CASH", "-", "Office Admin", "1200.00"),
                List.of("2026-07-02", "Stationery", "Chalk", "-", "-", "CASH", "-", "Office Admin", "300.00"));
        assertThat(all.summary()).contains(new SummaryItem("Total", "1500.00"));
        assertThat(all.columns().getLast()).isEqualTo(ReportColumn.money("Amount"));

        ReportTable utilities = run("expenses", Map.of("from", "2026-06-01", "to", "2026-07-31", "category", " utilities "));
        assertThat(utilities.rows()).hasSize(1);
        // In the order the report asked for them, which headings and file names use.
        assertThat(utilities.appliedParameters()).containsExactly(
                Map.entry("from", "2026-06-01"), Map.entry("to", "2026-07-31"), Map.entry("category", "utilities"));
    }

    @Test
    @DisplayName("paid invoices: settled in the range, with the day; part-paid ones are not")
    void paidInvoicesReport() {
        ReportTable june = run("paid-invoices", Map.of("from", "2026-06-01", "to", "2026-06-30"));
        assertThat(june.rows()).hasSize(1);
        assertThat(june.rows().getFirst()).containsSubsequence("2026-06", "Asha Pupil")
                .endsWith("Grade 5", "5000.00", "2026-06-15");
        assertThat(june.summary()).contains(new SummaryItem("Total", "5000.00"));

        assertThat(run("paid-invoices", Map.of("from", "2026-07-01", "to", "2026-07-31")).rows()).isEmpty();
        assertThat(run("paid-invoices", Map.of("from", "2026-06-01", "to", "2026-06-30",
                "classId", six.id().toString())).rows()).isEmpty();
    }

    @Test
    @DisplayName("discounts: the concession, the waived late fee kept since V25, and the reason")
    void discountsReport() {
        ReportTable table = run("discounts", Map.of("from", "2026-06-01", "to", "2026-06-30"));

        assertThat(table.rows()).hasSize(1);
        assertThat(table.rows().getFirst()).containsSubsequence("Ravi Pupil")
                .endsWith("Grade 5", "500.00", "200.00", "Parent was in hospital");
        assertThat(table.summary()).contains(
                new SummaryItem("Concessions", "500.00"), new SummaryItem("Late fees waived", "200.00"));
    }

    @Test
    @DisplayName("discounts: a waiver from before V25 says the amount was not recorded, and is not guessed")
    void discountsBeforeV25() {
        as(() -> jdbc.update("UPDATE invoices SET fine_waived_amount = NULL WHERE fine_waived"));

        ReportTable table = run("discounts", Map.of("from", "2026-06-01", "to", "2026-06-30"));
        assertThat(table.rows().getFirst()).contains(DiscountReport.NOT_RECORDED);
        assertThat(table.summary()).contains(
                new SummaryItem("Late fees waived", "0.00"), new SummaryItem("Waivers with no amount recorded", "1"));
    }

    @Test
    @DisplayName("salary: a month's slips with attendance, pay and status, and the totals")
    void salaryReport() {
        ReportTable table = run("salary", Map.of("month", "2026-06"));

        assertThat(table.rows()).hasSize(1);
        assertThat(table.rows().getFirst()).containsSubsequence("Priya Nair", "Mathematics teacher")
                .endsWith("30000.00", "0.00", "0.00", "0.00", "30000.00", "Draft", "-");
        assertThat(table.summary()).contains(
                new SummaryItem("Net pay", "30000.00"), new SummaryItem("Still to pay", "30000.00"));
        assertThatThrownBy(() -> run("salary", Map.of("month", "June")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("admissions: by admission date, with class, section and a parent's phone")
    void admissionsReport() {
        ReportTable table = run("admissions", Map.of("from", "2026-05-01", "to", "2026-06-30"));

        assertThat(table.rows()).extracting(row -> row.get(1)).containsExactly("Kiran Pupil", "Asha Pupil");
        assertThat(table.rows().get(1)).endsWith("Grade 5", "A", "2026-06-10", "-", "+919845000001");
        assertThat(table.summary()).contains(
                new SummaryItem("Admitted", "2"), new SummaryItem("Boys", "0"), new SummaryItem("Girls", "1"));
    }

    @Test
    @DisplayName("accounts summary: fees, loan repayments, expenses and net, month by month")
    void accountsSummary() {
        ReportTable table = run("accounts-summary", Map.of("fromMonth", "2026-06", "toMonth", "2026-08"));

        assertThat(table.rows()).containsExactly(
                List.of("2026-06", "7000.00", "0.00", "7000.00", "1200.00", "5800.00"),
                List.of("2026-07", "0.00", "0.00", "0.00", "300.00", "-300.00"),
                List.of("2026-08", "0.00", "1000.00", "1000.00", "6000.00", "-5000.00"));
        assertThat(table.summary()).contains(new SummaryItem("Net", "500.00"));

        assertThatThrownBy(() -> run("accounts-summary", Map.of("fromMonth", "2026-08", "toMonth", "2026-06")))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> run("accounts-summary", Map.of("fromMonth", "2024-01", "toMonth", "2026-01")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("another school's money and admissions are never in these reports")
    void schoolsKeptApart() {
        Long other = newSchool("Other");
        signInAs(other, "SCHOOL_ADMIN");
        in(other, () -> sessionRepository.save(new AcademicSession("2026-2027", START, LocalDate.of(2027, 3, 31), true)));

        assertThat(in(other, () -> reports.run("expenses",
                new ReportParameters(Map.of("from", "2026-06-01", "to", "2026-07-31")))).rows()).isEmpty();
        assertThat(in(other, () -> reports.run("accounts-summary",
                new ReportParameters(Map.of("fromMonth", "2026-06", "toMonth", "2026-08")))).summary())
                .contains(new SummaryItem("Net", "0.00"));
        assertThat(in(other, () -> reports.run("admissions",
                new ReportParameters(Map.of("from", "2026-05-01", "to", "2026-06-30")))).rows()).isEmpty();
    }

    @Test
    @DisplayName("a teacher runs admissions but no money; an accountant money and salary, not admissions")
    void permissions() {
        signInAs(schoolId, "TEACHER");
        assertThat(run("admissions", Map.of("from", "2026-05-01", "to", "2026-06-30")).rows()).hasSize(2);
        for (String id : List.of("expenses", "salary", "accounts-summary")) {
            assertThatThrownBy(() -> run(id, Map.of())).isInstanceOf(AccessDeniedException.class);
        }

        signInAs(schoolId, "ACCOUNTANT");
        assertThat(as(() -> reports.catalogue())).extracting(ReportDefinition::id)
                .contains("expenses", "paid-invoices", "discounts", "accounts-summary", "salary")
                .doesNotContain("admissions");
        assertThat(run("salary", Map.of("month", "2026-06")).rows()).hasSize(1);
        assertThatThrownBy(() -> run("admissions", Map.of())).isInstanceOf(AccessDeniedException.class);
    }

    // ---------------------------------------------------------------- fixtures

    private ReportTable run(String id, Map<String, String> parameters) {
        return as(() -> reports.run(id, new ReportParameters(parameters)));
    }

    private StudentDetail admit(String first, Gender gender, LocalDate admitted, SectionResponse section, String phone) {
        return as(() -> students.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), gender, admitted, null, null, null, null, null,
                null, null, null, null,
                List.of(new GuardianRequest("Lata", "Pupil", phone, null, null, null, null,
                        Relationship.MOTHER, true, false, false, null)),
                section.id(), null)));
    }

    private void pay(StudentDetail student, String amount, LocalDate on) {
        as(() -> payments.record(new RecordPaymentRequest(
                student.id(), new BigDecimal(amount), PaymentMethod.CASH, null, on, null, List.of())));
    }

    private void spend(String category, String description, String amount, LocalDate on) {
        as(() -> expenses.record(new ExpenseRequest(
                category, description, new BigDecimal(amount), on, PaymentMethod.CASH, null, null, null)));
    }

    private InvoiceSummary invoiceOf(StudentDetail student) {
        return as(() -> invoices.forStudent(student.id())).getFirst();
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "MR" + u, "mr" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Office", "Admin");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}

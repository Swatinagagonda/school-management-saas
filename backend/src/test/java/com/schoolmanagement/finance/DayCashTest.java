package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.daycash.DayCash;
import com.schoolmanagement.finance.daycash.DayCashService;
import com.schoolmanagement.finance.dto.ExpenseRequest;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.dto.ReversePaymentRequest;
import com.schoolmanagement.iam.permission.PermissionRepository;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.payroll.LoanService;
import com.schoolmanagement.payroll.dto.ApproveLoanRequest;
import com.schoolmanagement.payroll.dto.CreateLoanRequest;
import com.schoolmanagement.payroll.dto.LoanRepaymentRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The day-end cash, against one school's day.
 *
 * <p>Asha (accountant) takes 1,000 cash yesterday, and today 3,000 cash and
 * 2,000 by UPI, all from Kiran on the North campus; she records a 500 cash
 * expense for North and a 300 online one with no campus. Ravi (the head)
 * records a 200 cash expense with no campus, takes a 700 cash loan repayment
 * from Priya (main campus), and today reverses yesterday's 1,000.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Day-end cash")
class DayCashTest {

    @Autowired private DayCashService dayCash;
    @Autowired private PaymentController controller;
    @Autowired private PaymentService payments;
    @Autowired private ExpenseService expenses;
    @Autowired private FeeSetupService feeSetup;
    @Autowired private InvoiceService invoices;
    @Autowired private StudentService students;
    @Autowired private StaffService staffService;
    @Autowired private LoanService loans;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolClock clock;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private CampusRepository campusRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private LocalDate today;
    private UUID north;
    private Long asha;
    private Long ravi;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Cash");
        asha = user(schoolId, "ACCOUNTANT", "Asha", "Clerk");
        ravi = user(schoolId, "SCHOOL_ADMIN", "Ravi", "Head");
        signIn(ravi);
        today = as(() -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        as(() -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        // Staff are placed on the main campus; Kiran is on North.
        as(() -> campusRepository.save(new Campus("Main", "MAIN", true)));
        north = as(() -> campusRepository.save(new Campus("North", "NORTH", false)).getUuid());

        ClassResponse grade = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        SectionResponse section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        StudentDetail kiran = as(() -> students.admit(new StudentRequest(
                "Kiran", "Rao", LocalDate.of(2015, 1, 1), Gender.OTHER, today.minusDays(10), north, null, null,
                null, null, null, null, null, null, List.of(), section.id(), null)));
        var tuition = as(() -> feeSetup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("10000.00"), false, 0)));
        as(() -> feeSetup.createStructure(new FeeStructureRequest("Grade 5 fees", grade.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("10000.00"), FeeFrequency.MONTHLY, 28)))));
        as(() -> invoices.generate(new GenerateInvoicesRequest(
                YearMonth.from(today.minusDays(1)).toString(), today.minusDays(1), null, null)));

        signIn(asha);
        PaymentResponse yesterday = pay(kiran, "1000.00", PaymentMethod.CASH, today.minusDays(1));
        pay(kiran, "3000.00", PaymentMethod.CASH, today);
        pay(kiran, "2000.00", PaymentMethod.ONLINE, today);
        spend("500.00", PaymentMethod.CASH, north);
        spend("300.00", PaymentMethod.ONLINE, null);

        signIn(ravi);
        spend("200.00", PaymentMethod.CASH, null);
        StaffDetail priya = as(() -> staffService.hire(new StaffRequest(
                "Priya", "Nair", Gender.FEMALE, "+919000000001", "Teacher", StaffType.TEACHING,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, new BigDecimal("30000.00"), null)));
        var loan = as(() -> loans.request(new CreateLoanRequest(priya.id(), new BigDecimal("6000"),
                new BigDecimal("3000"), null, YearMonth.from(today).plusMonths(1).toString(), "Medical")));
        as(() -> loans.approve(loan.id(), new ApproveLoanRequest(today.minusDays(2), PaymentMethod.CASH, null)));
        as(() -> loans.repay(loan.id(), new LoanRepaymentRequest(new BigDecimal("700"), today, PaymentMethod.CASH, null)));
        as(() -> payments.reverse(yesterday.id(), new ReversePaymentRequest("Counterfeit note")));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("each person's cash for the day: fees, loans, spent, to hand over; non-cash not counted")
    void cashPerPerson() {
        DayCash day = as(() -> dayCash.forDay(null, null));

        assertThat(day.date()).isEqualTo(today);
        assertThat(day.allCampuses()).isTrue();
        assertThat(day.people()).containsExactly(
                new DayCash.PersonCash("Asha Clerk", "3000.00", "0.00", "500.00", "2500.00"),
                new DayCash.PersonCash("Ravi Head", "-1000.00", "700.00", "200.00", "-500.00"));
        assertThat(day.totals()).isEqualTo(new DayCash.PersonCash(null, "2000.00", "700.00", "700.00", "2000.00"));
    }

    @Test
    @DisplayName("a cash reversal counts on the day it was done and against the person who did it")
    void reversalOnItsOwnDay() {
        // Yesterday Asha took the 1,000; it stays on her yesterday...
        DayCash yesterday = as(() -> dayCash.forDay(today.minusDays(1), null));
        assertThat(yesterday.people()).containsExactly(
                new DayCash.PersonCash("Asha Clerk", "1000.00", "0.00", "0.00", "1000.00"));

        // ...and Ravi, who reversed it today, has it taken off his today -- not Asha's.
        DayCash now = as(() -> dayCash.forDay(today, null));
        assertThat(now.people()).filteredOn(p -> "Ravi Head".equals(p.name()))
                .extracting(DayCash.PersonCash::feesCash).containsExactly("-1000.00");
        assertThat(now.people()).filteredOn(p -> "Asha Clerk".equals(p.name()))
                .extracting(DayCash.PersonCash::feesCash).containsExactly("3000.00");
    }

    @Test
    @DisplayName("the day's expenses and loan repayments, with who recorded them")
    void linesAndTotals() {
        DayCash day = as(() -> dayCash.forDay(today, null));

        assertThat(day.expenses()).extracting(DayCash.ExpenseLine::amount, DayCash.ExpenseLine::method,
                        DayCash.ExpenseLine::recordedBy)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("500.00", "CASH", "Asha Clerk"),
                        org.assertj.core.groups.Tuple.tuple("300.00", "ONLINE", "Asha Clerk"),
                        org.assertj.core.groups.Tuple.tuple("200.00", "CASH", "Ravi Head"));
        assertThat(day.expensesTotal()).isEqualTo("1000.00");
        assertThat(day.staffNamesShown()).isTrue();
        assertThat(day.repayments()).singleElement().satisfies(r -> {
            assertThat(r.staffName()).isEqualTo("Priya Nair");
            assertThat(r.amount()).isEqualTo("700.00");
            assertThat(r.receivedBy()).isEqualTo("Ravi Head");
            assertThat(r.receiptNumber()).startsWith("LR-");
        });
        assertThat(day.repaymentsTotal()).isEqualTo("700.00");
    }

    @Test
    @DisplayName("one campus: its students' receipts and its expenses; no-campus entries only under all campuses")
    void oneCampus() {
        DayCash day = as(() -> dayCash.forDay(today, north));

        assertThat(day.allCampuses()).isFalse();
        assertThat(day.expenses()).extracting(DayCash.ExpenseLine::amount).containsExactly("500.00");
        // Priya is on the main campus, so her repayment is not North's.
        assertThat(day.repayments()).isEmpty();
        assertThat(day.people()).containsExactly(
                new DayCash.PersonCash("Asha Clerk", "3000.00", "0.00", "500.00", "2500.00"),
                new DayCash.PersonCash("Ravi Head", "-1000.00", "0.00", "0.00", "-1000.00"));
    }

    @Test
    @DisplayName("without payroll permission, a repayment shows no staff name or loan")
    void staffNamesNeedPayroll() {
        Long bursar = as(() -> {
            Role role = new Role(schoolId, "BURSAR", "Bursar", "Money, not pay", false);
            role.setPermissions(new HashSet<>(permissionRepository.findAllByCodeIn(List.of("report:financial", "invoice:read"))));
            role = roleRepository.save(role);
            User user = new User(schoolId, "bursar+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Bina", "Bursar");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        signIn(bursar);

        DayCash day = as(() -> controller.dayCash(null, null).getBody());
        assertThat(day.staffNamesShown()).isFalse();
        assertThat(day.repayments()).singleElement().satisfies(r -> {
            assertThat(r.staffName()).isNull();
            assertThat(r.loanNumber()).isNull();
            assertThat(r.amount()).isEqualTo("700.00");
        });
    }

    @Test
    @DisplayName("refused to a teacher, and for a day not yet come")
    void refused() {
        assertThatThrownBy(() -> as(() -> dayCash.forDay(today.plusDays(1), null)))
                .isInstanceOf(BusinessRuleException.class);

        signIn(user(schoolId, "TEACHER", "Tara", "Teacher"));
        assertThatThrownBy(() -> as(() -> controller.dayCash(null, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("another school's day is its own")
    void schoolsKeptApart() {
        Long other = newSchool("Other");
        signIn(other, user(other, "SCHOOL_ADMIN", "Omar", "Other"));

        DayCash theirs = in(other, () -> dayCash.forDay(null, null));
        assertThat(theirs.people()).isEmpty();
        assertThat(theirs.expenses()).isEmpty();
        assertThat(theirs.repayments()).isEmpty();
        assertThat(theirs.totals().toHandOver()).isEqualTo("0.00");
    }

    // ---------------------------------------------------------------- fixtures

    private PaymentResponse pay(StudentDetail student, String amount, PaymentMethod method, LocalDate on) {
        return as(() -> payments.record(new RecordPaymentRequest(student.id(), new BigDecimal(amount), method,
                method == PaymentMethod.CASH ? null : "UPI-" + amount, on, null, List.of())));
    }

    private void spend(String amount, PaymentMethod method, UUID campus) {
        as(() -> expenses.record(new ExpenseRequest("Utilities", "Bill " + amount, new BigDecimal(amount), today,
                method, null, method == PaymentMethod.CASH ? null : "REF-" + amount, campus)));
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "DC" + u, "dc" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private Long user(Long school, String roleCode, String first, String last) {
        return in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, first.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), first, last);
            user.addRole(role);
            return userRepository.save(user).getId();
        });
    }

    private void signIn(Long userId) {
        signIn(schoolId, userId);
    }

    private void signIn(Long school, Long userId) {
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}

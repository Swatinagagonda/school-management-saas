package com.schoolmanagement.dashboard;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.dashboard.dto.ClassBoard;
import com.schoolmanagement.dashboard.dto.ClassFees;
import com.schoolmanagement.dashboard.dto.MoneyFigures;
import com.schoolmanagement.finance.ExpenseService;
import com.schoolmanagement.finance.FeeFrequency;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.FeeSetupService;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.ExpenseRequest;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffRequest;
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
import com.schoolmanagement.portal.account.PortalAccountService;
import com.schoolmanagement.portal.account.dto.CreateParentAccountRequest;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The dashboard's figures, against a small school whose numbers are known.
 *
 * <p>Grade 5 A has Asha and Ravi, siblings with one mother, who has a portal
 * login; Grade 6 A has Kiran and a father. Grade 5 pays 5,000 a month. Today
 * Asha is present and Ravi on leave, Kiran is not marked; Asha's family pays
 * 3,000, and the school spends 1,200 today and 700 on the 1st of last month.
 * Dates are relative to the school's today, so the test means the same thing
 * on any day it runs.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Dashboard figures")
class DashboardFiguresTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private DashboardController controller;
    @Autowired private DashboardFiguresService figures;
    @Autowired private AcademicStructureService academics;
    @Autowired private StudentService students;
    @Autowired private StaffService staff;
    @Autowired private AttendanceService attendance;
    @Autowired private FeeSetupService feeSetup;
    @Autowired private InvoiceService invoices;
    @Autowired private PaymentService payments;
    @Autowired private ExpenseService expenses;
    @Autowired private PortalAccountService portalAccounts;
    @Autowired private SchoolClock clock;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private LocalDate today;
    private SectionResponse fiveA;
    private SectionResponse sixA;
    private StudentDetail asha;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Dash");
        signInAs(schoolId, "SCHOOL_ADMIN");
        today = as(() -> clock.today());

        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        as(() -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        // Every day a working day, so today's register can be taken whichever day the suite runs
        // (it failed on a Sunday: "SUNDAY is not a working day for this school").
        as(() -> calendar.updateSettings(new AttendanceSettingsRequest(
                EnumSet.allOf(DayOfWeek.class), new BigDecimal("75.00"), false, false)));
        ClassResponse five = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        ClassResponse six = as(() -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
        fiveA = as(() -> academics.createSection(five.id(), new SectionRequest("A", 40, null)));
        sixA = as(() -> academics.createSection(six.id(), new SectionRequest("A", 40, null)));

        asha = admit("Asha", Gender.FEMALE, fiveA, new GuardianRequest("Lata", "Rao", "+919845000001",
                null, null, null, null, Relationship.MOTHER, true, false, false, null));
        UUID mother = asha.guardians().getFirst().id();
        StudentDetail ravi = admit("Ravi", Gender.MALE, fiveA, new GuardianRequest("Lata", "Rao", "+919845000001",
                null, null, null, null, Relationship.MOTHER, true, false, false, mother));
        admit("Kiran", Gender.OTHER, sixA, new GuardianRequest("Mohan", "Das", "+919845000002",
                null, null, null, null, Relationship.FATHER, true, false, false, null));
        as(() -> portalAccounts.createParentAccount(mother, new CreateParentAccountRequest(
                "lata+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test", "Temporary-Pass-2026", false)));

        hire("Priya", Gender.FEMALE);
        hire("Meena", Gender.FEMALE);
        hire("Arun", Gender.MALE);

        as(() -> attendance.mark(new MarkAttendanceRequest(fiveA.id(), today, List.of(
                new StudentAttendanceEntry(asha.id(), AttendanceStatus.PRESENT, null),
                new StudentAttendanceEntry(ravi.id(), AttendanceStatus.EXCUSED, "Wedding")), false)));

        var tuition = as(() -> feeSetup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("5000.00"), false, 0)));
        as(() -> feeSetup.createStructure(new FeeStructureRequest("Grade 5 fees", five.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("5000.00"), FeeFrequency.MONTHLY, 10)))));
        as(() -> invoices.generate(new GenerateInvoicesRequest(YearMonth.from(today).toString(), today, null, null)));

        as(() -> payments.record(new RecordPaymentRequest(
                asha.id(), new BigDecimal("3000.00"), PaymentMethod.CASH, null, null, null, List.of())));
        spend("1200.00", today);
        spend("700.00", today.minusMonths(1).withDayOfMonth(1));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("money: today, this month, this financial year, dues and the net")
    void money() {
        MoneyFigures money = as(() -> figures.money());
        LocalDate lastMonth = today.minusMonths(1).withDayOfMonth(1);
        boolean lastMonthThisYear = !lastMonth.isBefore(money.yearStart());

        assertThat(money.today()).isEqualTo(today);
        assertThat(money.income()).isEqualTo(new MoneyFigures.Period("3000.00", "3000.00", "3000.00"));
        assertThat(money.expenses()).isEqualTo(new MoneyFigures.Period(
                "1200.00", "1200.00", lastMonthThisYear ? "1900.00" : "1200.00"));
        assertThat(money.netThisMonth()).isEqualTo("1800.00");
        assertThat(money.unpaidInvoices()).isEqualTo(2);
        assertThat(money.outstanding()).isEqualTo("7000.00");
    }

    @Test
    @DisplayName("twelve months for the charts, oldest first, each in its own month")
    void months() {
        List<MoneyFigures.Month> months = as(() -> figures.money()).months();

        assertThat(months).hasSize(12);
        assertThat(months.getLast()).isEqualTo(new MoneyFigures.Month(YearMonth.from(today).toString(),
                "3000.00", "1200.00", "10000.00", "3000.00", "7000.00"));
        assertThat(months.get(10)).isEqualTo(new MoneyFigures.Month(YearMonth.from(today).minusMonths(1).toString(),
                "0.00", "700.00", "0.00", "0.00", "0.00"));
        assertThat(months.getFirst().month()).isEqualTo(YearMonth.from(today).minusMonths(11).toString());
    }

    @Test
    @DisplayName("the financial year starts on 1 April")
    void financialYear() {
        assertThat(DashboardFiguresService.financialYearStart(LocalDate.of(2026, 3, 31)))
                .isEqualTo(LocalDate.of(2025, 4, 1));
        assertThat(DashboardFiguresService.financialYearStart(LocalDate.of(2026, 4, 1)))
                .isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(DashboardFiguresService.financialYearStart(LocalDate.of(2027, 1, 15)))
                .isEqualTo(LocalDate.of(2026, 4, 1));
    }

    @Test
    @DisplayName("students by gender, and parents counted once with their logins")
    void people() {
        var kids = as(() -> figures.students());
        assertThat(kids).isEqualTo(new com.schoolmanagement.dashboard.dto.PeopleFigures.Students(3, 1, 1, 1, 2, 1));

        var team = as(() -> figures.staff());
        assertThat(team).isEqualTo(new com.schoolmanagement.dashboard.dto.PeopleFigures.Staff(3, 1, 2, 0));
    }

    @Test
    @DisplayName("the class-wise table: strength, present, absent, leave and not marked, with totals")
    void classes() {
        ClassBoard board = as(() -> figures.classes(null));

        assertThat(board.date()).isEqualTo(today);
        assertThat(board.rows()).containsExactly(
                new ClassBoard.Row(fiveA.id(), "Grade 5", "A", 2, 1, 0, 1, 0),
                new ClassBoard.Row(sixA.id(), "Grade 6", "A", 1, 0, 0, 0, 1));
        assertThat(board.totals()).isEqualTo(new ClassBoard.Totals(3, 1, 0, 1, 1));

        assertThatThrownBy(() -> as(() -> figures.classes(today.plusDays(1))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("fees per section for the month, totalled on the server")
    void classFees() {
        ClassFees fees = as(() -> figures.classFees(null));

        assertThat(fees.month()).isEqualTo(YearMonth.from(today).toString());
        assertThat(fees.rows()).containsExactly(
                new ClassFees.Row(fiveA.id(), "Grade 5", "A", "10000.00", "3000.00", "7000.00"),
                new ClassFees.Row(sixA.id(), "Grade 6", "A", "0.00", "0.00", "0.00"));
        assertThat(fees.totals()).isEqualTo(new ClassFees.Row(null, null, null, "10000.00", "3000.00", "7000.00"));

        assertThat(as(() -> figures.classFees(YearMonth.from(today).minusMonths(1).toString())).totals().billed())
                .isEqualTo("0.00");
        assertThatThrownBy(() -> as(() -> figures.classFees("last month")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("another school's money and people are never counted")
    void schoolsKeptApart() {
        Long other = newSchool("Other");
        in(other, () -> expenses.record(new ExpenseRequest(
                "Utilities", "Electricity", new BigDecimal("99999.00"), today, PaymentMethod.CASH, null, null, null)));
        in(other, () -> staff.hire(staffRequest("Other", Gender.MALE)));

        assertThat(as(() -> figures.money()).expenses().today()).isEqualTo("1200.00");
        assertThat(as(() -> figures.staff()).total()).isEqualTo(3);

        assertThat(in(other, () -> figures.money()).expenses().today()).isEqualTo("99999.00");
        assertThat(in(other, () -> figures.money()).income().today()).isEqualTo("0.00");
        assertThat(in(other, () -> figures.students()).total()).isZero();
        assertThat(in(other, () -> figures.classes(null)).rows()).isEmpty();
    }

    @Test
    @DisplayName("a teacher sees registers but no money; an accountant money but no registers")
    void permissions() {
        signInAs(schoolId, "TEACHER");
        assertThat(as(() -> controller.classes(null)).getBody().rows()).hasSize(2);
        assertThat(as(() -> controller.students()).getBody().total()).isEqualTo(3);
        assertThatThrownBy(() -> as(() -> controller.money())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(() -> controller.classFees(null))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(() -> controller.staff())).isInstanceOf(AccessDeniedException.class);

        signInAs(schoolId, "ACCOUNTANT");
        assertThat(as(() -> controller.money()).getBody().outstanding()).isEqualTo("7000.00");
        assertThat(as(() -> controller.classFees(null)).getBody().rows()).hasSize(2);
        assertThatThrownBy(() -> as(() -> controller.classes(null))).isInstanceOf(AccessDeniedException.class);
    }

    // ---------------------------------------------------------------- fixtures

    private StudentDetail admit(String first, Gender gender, SectionResponse section, GuardianRequest parent) {
        return as(() -> students.admit(new StudentRequest(
                first, "Rao", LocalDate.of(2015, 1, 1), gender, today, null, null, null, null, null,
                null, null, null, null, List.of(parent), section.id(), null)));
    }

    private void hire(String first, Gender gender) {
        as(() -> staff.hire(staffRequest(first, gender)));
    }

    private StaffRequest staffRequest(String first, Gender gender) {
        return new StaffRequest(first, "Teacher", gender, "+919000000001", "Teacher", StaffType.TEACHING,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, new BigDecimal("30000.00"), null);
    }

    private void spend(String amount, LocalDate on) {
        as(() -> expenses.record(new ExpenseRequest(
                "Utilities", "Electricity", new BigDecimal(amount), on, PaymentMethod.CASH, null, null, null)));
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "DF" + u, "df" + u, premium)).getId();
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
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Dash", "Board");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}

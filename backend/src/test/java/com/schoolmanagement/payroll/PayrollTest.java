package com.schoolmanagement.payroll;

import tools.jackson.databind.ObjectMapper;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.HolidayType;
import com.schoolmanagement.attendance.dto.HolidayRequest;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.attendance.staff.StaffCheckinService;
import com.schoolmanagement.attendance.staff.dto.MarkStaffDayRequest;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.Expense;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.payroll.dto.CreateSlipRequest;
import com.schoolmanagement.payroll.dto.GenerateSalaryResult;
import com.schoolmanagement.payroll.dto.PaySlipRequest;
import com.schoolmanagement.payroll.dto.PayPeriodRequest;
import com.schoolmanagement.payroll.dto.PayrollSettingsRequest;
import com.schoolmanagement.payroll.dto.SalaryMonth;
import com.schoolmanagement.payroll.dto.SalarySlipResponse;
import com.schoolmanagement.payroll.dto.SalarySlipSheet;
import com.schoolmanagement.payroll.dto.SlipLineRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Staff salaries from end to end: the register, generating a month, bonuses
 * and deductions, issuing, paying and printing.
 *
 * <p>August 2026: 31 days, Sundays off (the default week), 26 working days.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Payroll")
class PayrollTest {

    private static final String AUGUST = "2026-08";
    private static final LocalDate AUG_4 = LocalDate.of(2026, 8, 4);
    private static final LocalDate AUG_5 = LocalDate.of(2026, 8, 5);

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private PayrollService payroll;
    @Autowired private StaffService staffService;
    @Autowired private StaffCheckinService checkin;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;

    private Long schoolId;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Payroll");
        signInAs(schoolId, "SCHOOL_ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "PY" + u, "py" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private Long user(Long school, String roleCode) {
        return in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Pay", "Clerk");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = user(school, roleCode);
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private String token(Long school, String roleCode) {
        Long userId = user(school, roleCode);
        User user = in(school, () -> userRepository.findById(userId).orElseThrow());
        return jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private StaffDetail hire(Long school, String first, String basic) {
        return hire(school, first, basic, LocalDate.of(2020, 4, 1));
    }

    private StaffDetail hire(Long school, String first, String basic, LocalDate joined) {
        return in(school, () -> staffService.hire(new StaffRequest(
                first, "Teacher", Gender.FEMALE, "+919000000001", "Teacher", StaffType.TEACHING,
                joined, LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, basic == null ? null : new BigDecimal(basic), null)));
    }

    private void mark(LocalDate day, StaffAttendanceStatus status, StaffDetail... staff) {
        as(() -> checkin.markDay(new MarkStaffDayRequest(day, Arrays.stream(staff)
                .map(s -> new MarkStaffDayRequest.Entry(s.id(), status, null)).toList())));
    }

    private SalaryMonth august() {
        return as(() -> payroll.month(AUGUST));
    }

    private SalarySlipResponse slipOf(StaffDetail staff) {
        return august().slips().stream()
                .filter(s -> s.staffId().equals(staff.id()) && s.status() != SalarySlipStatus.CANCELLED)
                .findFirst().orElseThrow();
    }

    private GenerateSalaryResult generate() {
        return as(() -> payroll.generate(AUGUST));
    }

    private SalarySlipResponse line(SalarySlipResponse slip, SlipLineKind kind, String label, String amount) {
        return as(() -> payroll.addLine(slip.id(), new SlipLineRequest(kind, label, new BigDecimal(amount))));
    }

    private List<Expense> salaryExpenses(Long school) {
        return in(school, () -> expenseRepository.findAll().stream()
                .filter(e -> e.getCategory().equals(PayrollService.EXPENSE_CATEGORY)).toList());
    }

    // =====================================================================

    @Nested
    @DisplayName("Generating a month")
    class Generating {

        @Test
        @DisplayName("everyone on the payroll gets a draft worked out from the register")
        void fromTheRegister() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            StaffDetail ravi = hire(schoolId, "Ravi", "62000.00");
            mark(AUG_4, StaffAttendanceStatus.ABSENT, priya);
            mark(AUG_5, StaffAttendanceStatus.HALF_DAY, ravi);
            mark(AUG_5, StaffAttendanceStatus.PRESENT, priya);

            GenerateSalaryResult result = generate();

            assertThat(result.created()).isEqualTo(2);
            assertThat(result.skipped()).isEmpty();
            SalarySlipResponse p = slipOf(priya);
            assertThat(p.status()).isEqualTo(SalarySlipStatus.DRAFT);
            assertThat(p.slipNumber()).startsWith("SAL-");
            assertThat(p.basisDays()).isEqualTo(31);
            assertThat(p.absentDays()).isEqualTo(1);
            assertThat(p.presentDays()).isEqualTo(1);
            assertThat(p.unmarkedDays()).isEqualTo(24);
            assertThat(p.offDays()).isEqualTo(5);
            assertThat(p.attendanceCut()).isEqualTo("1000.00");
            assertThat(p.netPay()).isEqualTo("30000.00");
            assertThat(slipOf(ravi).cutDays()).isEqualTo("0.5");
            assertThat(slipOf(ravi).netPay()).isEqualTo("61000.00");
        }

        @Test
        @DisplayName("no basic salary is skipped with the reason; someone who has left is not included")
        void skipped() {
            hire(schoolId, "Unpaid", null);
            StaffDetail gone = hire(schoolId, "Gone", "30000.00");
            as(() -> staffService.changeStatus(gone.id(), new UpdateStaffStatusRequest(StaffStatus.RESIGNED, "Moved")));
            hire(schoolId, "Later", "30000.00", LocalDate.of(2026, 9, 1));

            GenerateSalaryResult result = generate();

            assertThat(result.created()).isZero();
            assertThat(result.skipped()).extracting(GenerateSalaryResult.Skipped::reason)
                    .containsExactly("No basic salary on their profile");
            assertThat(august().slips()).isEmpty();
            assertThat(august().eligible()).isEqualTo(1);
        }

        @Test
        @DisplayName("someone who left during the month can be given a slip on their own")
        void leaver() {
            StaffDetail gone = hire(schoolId, "Gone", "31000.00");
            as(() -> staffService.changeStatus(gone.id(), new UpdateStaffStatusRequest(StaffStatus.RESIGNED, "Moved")));

            SalarySlipResponse slip = as(() -> payroll.generateOne(new CreateSlipRequest(gone.id(), AUGUST)));

            assertThat(slip.staffName()).isEqualTo("Gone Teacher");
            assertThat(slip.netPay()).isEqualTo("31000.00");
        }

        @Test
        @DisplayName("generating again refreshes drafts from the register and keeps their bonuses")
        void refresh() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            line(slipOf(priya), SlipLineKind.BONUS, "Festival bonus", "2000.00");
            String number = slipOf(priya).slipNumber();

            mark(AUG_4, StaffAttendanceStatus.ABSENT, priya);
            GenerateSalaryResult again = generate();

            assertThat(again.refreshed()).isEqualTo(1);
            SalarySlipResponse slip = slipOf(priya);
            assertThat(slip.slipNumber()).isEqualTo(number);
            assertThat(slip.attendanceCut()).isEqualTo("1000.00");
            assertThat(slip.bonusTotal()).isEqualTo("2000.00");
            assertThat(slip.netPay()).isEqualTo("32000.00");
        }

        @Test
        @DisplayName("an issued slip is never changed by generating again")
        void issuedIsLocked() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            as(() -> payroll.issue(slipOf(priya).id()));

            mark(AUG_4, StaffAttendanceStatus.ABSENT, priya);
            GenerateSalaryResult again = generate();

            assertThat(again.locked()).isEqualTo(1);
            assertThat(slipOf(priya).netPay()).isEqualTo("31000.00");
            assertThat(slipOf(priya).absentDays()).isZero();
        }

        @Test
        @DisplayName("a school-wide holiday is paid even when the register says absent")
        void holiday() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            as(() -> calendar.createHoliday(new HolidayRequest(AUG_4, "Founders' day", HolidayType.SCHOOL, null)));
            mark(AUG_4, StaffAttendanceStatus.ABSENT, priya);

            generate();

            assertThat(slipOf(priya).offDays()).isEqualTo(6);
            assertThat(slipOf(priya).netPay()).isEqualTo("31000.00");
        }

        @Test
        @DisplayName("the school's rule applies: working-day basis and the late rule")
        void schoolRule() {
            StaffDetail priya = hire(schoolId, "Priya", "26000.00");
            as(() -> payroll.updateSettings(new PayrollSettingsRequest(DayBasis.WORKING_DAYS, 2)));
            mark(AUG_4, StaffAttendanceStatus.LATE, priya);
            mark(AUG_5, StaffAttendanceStatus.LATE, priya);

            generate();

            SalarySlipResponse slip = slipOf(priya);
            assertThat(slip.dayBasis()).isEqualTo(DayBasis.WORKING_DAYS);
            assertThat(slip.basisDays()).isEqualTo(26);
            assertThat(slip.lateDays()).isEqualTo(2);
            assertThat(slip.netPay()).isEqualTo("25000.00");
        }

        @Test
        @DisplayName("a month that has not started cannot be worked out")
        void futureMonth() {
            hire(schoolId, "Priya", "31000.00");
            String later = YearMonth.now().plusMonths(2).toString();

            assertThatThrownBy(() -> as(() -> payroll.generate(later)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("has not started");
            assertThatThrownBy(() -> as(() -> payroll.generate("2026-13")))
                    .isInstanceOf(BusinessRuleException.class);
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Bonuses, deductions, issuing and paying")
    class Lifecycle {

        @Test
        @DisplayName("bonuses add, deductions take away, and a deduction larger than the pay is refused")
        void lines() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            SalarySlipResponse slip = slipOf(priya);

            line(slip, SlipLineKind.BONUS, "Festival bonus", "2000.00");
            SalarySlipResponse after = line(slip, SlipLineKind.DEDUCTION, "Advance recovery", "1500.00");

            assertThat(after.bonusTotal()).isEqualTo("2000.00");
            assertThat(after.deductionTotal()).isEqualTo("1500.00");
            assertThat(after.netPay()).isEqualTo("31500.00");
            assertThat(after.lines()).extracting(SalarySlipResponse.Line::label)
                    .containsExactly("Festival bonus", "Advance recovery");

            assertThatThrownBy(() -> line(slip, SlipLineKind.DEDUCTION, "Too much", "40000.00"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("31500.00");

            SalarySlipResponse removed = as(() -> payroll.removeLine(slip.id(), after.lines().get(0).id()));
            assertThat(removed.netPay()).isEqualTo("29500.00");
        }

        @Test
        @DisplayName("issuing locks the slip; paying records an expense under Staff salaries")
        void issueAndPay() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            SalarySlipResponse slip = slipOf(priya);
            line(slip, SlipLineKind.BONUS, "Festival bonus", "2000.00");

            as(() -> payroll.issue(slip.id()));
            assertThatThrownBy(() -> line(slip, SlipLineKind.BONUS, "Late extra", "100.00"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Only a draft slip can be added to");

            SalarySlipResponse paid = as(() -> payroll.pay(slip.id(),
                    new PaySlipRequest(LocalDate.of(2026, 9, 1), PaymentMethod.BANK_TRANSFER, "NEFT-778812")));

            assertThat(paid.status()).isEqualTo(SalarySlipStatus.PAID);
            assertThat(paid.paidOn()).isEqualTo(LocalDate.of(2026, 9, 1));
            List<Expense> expenses = salaryExpenses(schoolId);
            assertThat(expenses).hasSize(1);
            assertThat(expenses.get(0).getAmount()).isEqualByComparingTo("33000.00");
            assertThat(expenses.get(0).getPaymentMethod()).isEqualTo(PaymentMethod.BANK_TRANSFER);
            assertThat(expenses.get(0).getReferenceNumber()).isEqualTo("NEFT-778812");
            assertThat(expenses.get(0).getDescription()).contains("August 2026", "Priya Teacher", slip.slipNumber());

            SalaryMonth month = august();
            assertThat(month.totals().paid()).isEqualTo(1);
            assertThat(month.totals().paidTotal()).isEqualTo("33000.00");
            assertThat(month.totals().unpaidTotal()).isEqualTo("0.00");
        }

        @Test
        @DisplayName("paying needs an issued slip, a date not in the future, and a reference for a bank transfer")
        void payRules() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            SalarySlipResponse slip = slipOf(priya);
            PaySlipRequest cash = new PaySlipRequest(LocalDate.of(2026, 9, 1), PaymentMethod.CASH, null);

            assertThatThrownBy(() -> as(() -> payroll.pay(slip.id(), cash)))
                    .hasMessageContaining("Issue the slip");
            as(() -> payroll.issue(slip.id()));
            assertThatThrownBy(() -> as(() -> payroll.pay(slip.id(),
                    new PaySlipRequest(LocalDate.of(2026, 9, 1), PaymentMethod.BANK_TRANSFER, " "))))
                    .hasMessageContaining("reference");
            assertThatThrownBy(() -> as(() -> payroll.pay(slip.id(),
                    new PaySlipRequest(LocalDate.now().plusDays(3), PaymentMethod.CASH, null))))
                    .hasMessageContaining("future");
            assertThat(salaryExpenses(schoolId)).isEmpty();

            as(() -> payroll.pay(slip.id(), cash));
            assertThatThrownBy(() -> as(() -> payroll.pay(slip.id(), cash))).hasMessageContaining("already paid");
            assertThat(salaryExpenses(schoolId)).hasSize(1);
        }

        @Test
        @DisplayName("issue all issues every draft at once")
        void issueAll() {
            hire(schoolId, "Priya", "31000.00");
            hire(schoolId, "Ravi", "31000.00");
            generate();

            SalaryMonth month = as(() -> payroll.issueAll(AUGUST));

            assertThat(month.totals().issued()).isEqualTo(2);
            assertThat(month.totals().drafts()).isZero();
            assertThat(month.totals().netTotal()).isEqualTo("62000.00");
        }

        @Test
        @DisplayName("an issued slip can be cancelled with a reason and the month generated again; a paid one cannot")
        void cancel() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            StaffDetail ravi = hire(schoolId, "Ravi", "31000.00");
            generate();
            SalarySlipResponse p = slipOf(priya);
            SalarySlipResponse r = slipOf(ravi);
            as(() -> payroll.issueAll(AUGUST));
            as(() -> payroll.pay(r.id(), new PaySlipRequest(LocalDate.of(2026, 9, 1), PaymentMethod.CASH, null)));

            SalarySlipResponse cancelled = as(() -> payroll.cancel(p.id(), "Wrong attendance"));
            assertThat(cancelled.status()).isEqualTo(SalarySlipStatus.CANCELLED);
            assertThat(cancelled.cancelReason()).isEqualTo("Wrong attendance");
            assertThatThrownBy(() -> as(() -> payroll.cancel(r.id(), "Oops")))
                    .hasMessageContaining("paid slip cannot be cancelled");

            GenerateSalaryResult again = generate();
            assertThat(again.created()).isEqualTo(1);
            assertThat(again.locked()).isEqualTo(1);
            SalarySlipResponse fresh = slipOf(priya);
            assertThat(fresh.id()).isNotEqualTo(p.id());
            assertThat(fresh.status()).isEqualTo(SalarySlipStatus.DRAFT);
            assertThat(august().slips()).hasSize(3);
            assertThat(august().totals().slips()).isEqualTo(2);
        }

        @Test
        @DisplayName("a draft can be deleted; an issued slip cannot")
        void deleteDraft() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            SalarySlipResponse slip = slipOf(priya);

            as(() -> {
                payroll.deleteDraft(slip.id());
                return null;
            });
            assertThat(august().slips()).isEmpty();

            generate();
            SalarySlipResponse again = slipOf(priya);
            as(() -> payroll.issue(again.id()));
            assertThatThrownBy(() -> as(() -> {
                payroll.deleteDraft(again.id());
                return null;
            })).hasMessageContaining("Only a draft slip can be deleted");
        }

        @Test
        @DisplayName("the printout carries the letterhead and net pay in words")
        void print() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            SalarySlipResponse slip = slipOf(priya);

            SalarySlipSheet one = as(() -> payroll.print(slip.id()));
            assertThat(one.school().name()).startsWith("Payroll");
            assertThat(one.slips().get(0).netInWords()).isEqualTo("Rupees Thirty One Thousand Only");

            assertThat(as(() -> payroll.printMonth(AUGUST)).slips()).isEmpty();
            as(() -> payroll.issue(slip.id()));
            assertThat(as(() -> payroll.printMonth(AUGUST)).slips()).hasSize(1);
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Isolation and permissions")
    class Isolation {

        @Test
        @DisplayName("another school sees none of our slips")
        void schools() {
            StaffDetail priya = hire(schoolId, "Priya", "31000.00");
            generate();
            SalarySlipResponse ours = slipOf(priya);
            Long other = newSchool("Other");

            assertThat(in(other, () -> payroll.month(AUGUST)).slips()).isEmpty();
            assertThatThrownBy(() -> in(other, () -> payroll.get(ours.id())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("admins and accountants may see pay; teachers and other staff may not")
        void permissions() throws Exception {
            hire(schoolId, "Priya", "31000.00");
            String body = json.writeValueAsString(new PayPeriodRequest(AUGUST));

            for (String role : List.of("TEACHER", "STAFF")) {
                mvc.perform(get("/api/v1/payroll/months/" + AUGUST)
                                .header("Authorization", "Bearer " + token(schoolId, role)))
                        .andExpect(status().isForbidden());
                mvc.perform(post("/api/v1/payroll/generate").contentType(MediaType.APPLICATION_JSON).content(body)
                                .header("Authorization", "Bearer " + token(schoolId, role)))
                        .andExpect(status().isForbidden());
            }

            mvc.perform(post("/api/v1/payroll/generate").contentType(MediaType.APPLICATION_JSON).content(body)
                            .header("Authorization", "Bearer " + token(schoolId, "ACCOUNTANT")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.created").value(1));
            mvc.perform(get("/api/v1/payroll/months/" + AUGUST)
                            .header("Authorization", "Bearer " + token(schoolId, "SCHOOL_ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.slips[0].netPay").value("31000.00"));
            mvc.perform(get("/api/v1/payroll/months/2026-8")
                            .header("Authorization", "Bearer " + token(schoolId, "SCHOOL_ADMIN")))
                    .andExpect(status().isUnprocessableEntity());
        }
    }
}

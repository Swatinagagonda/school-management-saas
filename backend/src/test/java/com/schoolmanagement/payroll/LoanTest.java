package com.schoolmanagement.payroll;

import tools.jackson.databind.ObjectMapper;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.Expense;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.payroll.dto.ApproveLoanRequest;
import com.schoolmanagement.payroll.dto.CreateLoanRequest;
import com.schoolmanagement.payroll.dto.LoanDetail;
import com.schoolmanagement.payroll.dto.LoanReceiptPrint;
import com.schoolmanagement.payroll.dto.LoanRepaymentRequest;
import com.schoolmanagement.payroll.dto.LoanRepaymentResponse;
import com.schoolmanagement.payroll.dto.LoanResponse;
import com.schoolmanagement.payroll.dto.SalarySlipResponse;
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
 * Staff loans: requested, approved by a school admin, repaid from salary
 * month by month, skipped, settled by hand, and reopened by a cancelled slip.
 *
 * <p>Months July to September 2026, all in the past, so salaries can be
 * generated for them. Nothing is marked on the register, so each month pays
 * the full basic.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff loans")
class LoanTest {

    private static final String JULY = "2026-07";
    private static final String AUGUST = "2026-08";
    private static final String SEPTEMBER = "2026-09";
    private static final LocalDate HANDED_OVER = LocalDate.of(2026, 6, 25);

    @Autowired private LoanService loans;
    @Autowired private PayrollService payroll;
    @Autowired private StaffService staffService;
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
        schoolId = newSchool("Loans");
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
            return schoolRepository.save(new School(prefix + " " + u, "LN" + u, "ln" + u, premium)).getId();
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
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Loan", "Clerk");
            user.addRole(role);
            return userRepository.save(user).getId();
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

    private StaffDetail hire(String first, String basic) {
        return as(() -> staffService.hire(new StaffRequest(
                first, "Teacher", Gender.FEMALE, "+919000000001", "Teacher", StaffType.TEACHING,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, new BigDecimal(basic), null)));
    }

    private LoanResponse request(StaffDetail staff, String amount, String instalment) {
        return as(() -> loans.request(new CreateLoanRequest(staff.id(), new BigDecimal(amount),
                new BigDecimal(instalment), null, JULY, "Medical expenses")));
    }

    private LoanResponse approved(StaffDetail staff, String amount, String instalment) {
        LoanResponse loan = request(staff, amount, instalment);
        return as(() -> loans.approve(loan.id(), new ApproveLoanRequest(HANDED_OVER, PaymentMethod.CASH, null)));
    }

    private SalarySlipResponse slip(StaffDetail staff, String period) {
        return as(() -> payroll.month(period)).slips().stream()
                .filter(s -> s.staffId().equals(staff.id()) && s.status() != SalarySlipStatus.CANCELLED)
                .findFirst().orElseThrow();
    }

    private SalarySlipResponse generate(StaffDetail staff, String period) {
        as(() -> payroll.generate(period));
        return slip(staff, period);
    }

    private SalarySlipResponse issue(SalarySlipResponse slip) {
        return as(() -> payroll.issue(slip.id()));
    }

    private LoanResponse loan(LoanResponse loan) {
        return as(() -> loans.get(loan.id())).loan();
    }

    private static List<SalarySlipResponse.Line> loanLines(SalarySlipResponse slip) {
        return slip.lines().stream().filter(l -> l.loanId() != null).toList();
    }

    // =====================================================================

    @Nested
    @DisplayName("Requesting and approving")
    class Requesting {

        @Test
        @DisplayName("a number of months gives the instalment, rounded up to the rupee")
        void months() {
            StaffDetail priya = hire("Priya", "31000.00");

            LoanResponse loan = as(() -> loans.request(new CreateLoanRequest(priya.id(), new BigDecimal("20000"),
                    null, 3, JULY, "Wedding")));

            assertThat(loan.status()).isEqualTo(StaffLoanStatus.REQUESTED);
            assertThat(loan.loanNumber()).startsWith("LN-");
            assertThat(loan.instalment()).isEqualTo("6667.00");
            assertThat(loan.remaining()).isEqualTo("20000.00");
        }

        @Test
        @DisplayName("either an instalment or months, never both; someone who has left cannot borrow")
        void badRequests() {
            StaffDetail priya = hire("Priya", "31000.00");
            assertThatThrownBy(() -> as(() -> loans.request(new CreateLoanRequest(priya.id(), new BigDecimal("1000"),
                    new BigDecimal("100"), 10, JULY, "x")))).hasMessageContaining("not both");
            assertThatThrownBy(() -> as(() -> loans.request(new CreateLoanRequest(priya.id(), new BigDecimal("1000"),
                    null, null, JULY, "x")))).hasMessageContaining("either");
            assertThatThrownBy(() -> request(priya, "1000", "2000")).hasMessageContaining("more than the loan");

            as(() -> staffService.changeStatus(priya.id(), new UpdateStaffStatusRequest(StaffStatus.RESIGNED, "Moved")));
            assertThatThrownBy(() -> request(priya, "1000", "500")).hasMessageContaining("not on the payroll");
        }

        @Test
        @DisplayName("approving records the money handed over as an expense under Staff loans")
        void approve() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = request(priya, "20000", "2000");

            LoanResponse done = as(() -> loans.approve(loan.id(),
                    new ApproveLoanRequest(HANDED_OVER, PaymentMethod.BANK_TRANSFER, "NEFT-1001")));

            assertThat(done.status()).isEqualTo(StaffLoanStatus.APPROVED);
            assertThat(done.disbursedOn()).isEqualTo(HANDED_OVER);
            List<Expense> out = as(() -> expenseRepository.findAll().stream()
                    .filter(e -> e.getCategory().equals(LoanService.EXPENSE_CATEGORY)).toList());
            assertThat(out).hasSize(1);
            assertThat(out.get(0).getAmount()).isEqualByComparingTo("20000.00");
            assertThat(out.get(0).getReferenceNumber()).isEqualTo("NEFT-1001");

            assertThatThrownBy(() -> as(() -> loans.reject(loan.id(), "Too late")))
                    .hasMessageContaining("already approved");
        }

        @Test
        @DisplayName("a request that is not approved is never deducted; a rejected one keeps its reason")
        void notApproved() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = request(priya, "5000", "2000");

            assertThat(loanLines(generate(priya, JULY))).isEmpty();
            LoanResponse rejected = as(() -> loans.reject(loan.id(), "Already has an advance"));
            assertThat(rejected.status()).isEqualTo(StaffLoanStatus.REJECTED);
            assertThat(rejected.decisionNote()).isEqualTo("Already has an advance");
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Repaying from salary")
    class FromSalary {

        @Test
        @DisplayName("each month deducts the instalment; the balance moves when the slip is issued; it closes at zero")
        void monthByMonth() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "5000", "2000");

            SalarySlipResponse july = generate(priya, JULY);
            assertThat(loanLines(july)).singleElement().satisfies(line -> {
                assertThat(line.label()).isEqualTo("Loan repayment " + loan.loanNumber());
                assertThat(line.amount()).isEqualTo("2000.00");
                assertThat(line.balanceAfter()).isEqualTo("3000.00");
            });
            assertThat(july.netPay()).isEqualTo("29000.00");
            assertThat(loan(loan).remaining()).isEqualTo("5000.00");

            issue(july);
            assertThat(loan(loan).remaining()).isEqualTo("3000.00");

            issue(generate(priya, AUGUST));
            SalarySlipResponse september = generate(priya, SEPTEMBER);
            assertThat(loanLines(september).get(0).amount()).isEqualTo("1000.00");
            assertThat(loanLines(september).get(0).balanceAfter()).isEqualTo("0.00");
            issue(september);

            LoanResponse closed = loan(loan);
            assertThat(closed.status()).isEqualTo(StaffLoanStatus.CLOSED);
            assertThat(closed.repaid()).isEqualTo("5000.00");
            assertThat(closed.remaining()).isEqualTo("0.00");

            LoanDetail detail = as(() -> loans.get(loan.id()));
            assertThat(detail.history()).extracting(LoanDetail.Entry::balanceAfter)
                    .containsExactly("3000.00", "1000.00", "0.00");
        }

        @Test
        @DisplayName("two drafts never deduct the same money twice")
        void draftsShare() {
            StaffDetail priya = hire("Priya", "31000.00");
            approved(priya, "3000", "2000");

            assertThat(loanLines(generate(priya, JULY)).get(0).amount()).isEqualTo("2000.00");
            assertThat(loanLines(generate(priya, AUGUST)).get(0).amount()).isEqualTo("1000.00");
            assertThat(loanLines(generate(priya, SEPTEMBER))).isEmpty();
        }

        @Test
        @DisplayName("never more than the pay left: net pay stays at zero, and the loan runs longer")
        void cappedByPay() {
            StaffDetail priya = hire("Priya", "3100.00");
            approved(priya, "10000", "5000");

            SalarySlipResponse july = generate(priya, JULY);

            assertThat(loanLines(july).get(0).amount()).isEqualTo("3100.00");
            assertThat(july.netPay()).isEqualTo("0.00");
        }

        @Test
        @DisplayName("a skipped month stays skipped when generated again, and can be taken back")
        void skip() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "5000", "2000");
            SalarySlipResponse july = generate(priya, JULY);

            SalarySlipResponse skipped = as(() -> payroll.skipLoan(july.id(), loan.id()));
            assertThat(loanLines(skipped)).isEmpty();
            assertThat(skipped.netPay()).isEqualTo("31000.00");
            assertThat(skipped.skippedLoans()).extracting(SalarySlipResponse.SkippedLoan::loanNumber)
                    .containsExactly(loan.loanNumber());

            assertThat(loanLines(generate(priya, JULY))).isEmpty();
            assertThat(as(() -> loans.get(loan.id())).skippedPeriods()).containsExactly(JULY);

            SalarySlipResponse back = as(() -> payroll.unskipLoan(july.id(), loan.id()));
            assertThat(loanLines(back).get(0).amount()).isEqualTo("2000.00");
            assertThat(back.skippedLoans()).isEmpty();
        }

        @Test
        @DisplayName("a repayment by hand recorded before a slip counts in the slip's balance, whatever month the slip is for")
        void repaidBeforeTheSlip() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "6000", "3000");
            // Paid back in September, before July's salary is generated.
            as(() -> loans.repay(loan.id(), new LoanRepaymentRequest(new BigDecimal("1000"),
                    LocalDate.of(2026, 9, 10), PaymentMethod.CASH, null)));

            SalarySlipResponse july = generate(priya, JULY);

            assertThat(loanLines(july).get(0).amount()).isEqualTo("3000.00");
            assertThat(loanLines(july).get(0).balanceAfter()).isEqualTo("2000.00");
            // The loan's history agrees, in the order things were recorded.
            assertThat(as(() -> loans.get(loan.id())).history())
                    .extracting(LoanDetail.Entry::source, LoanDetail.Entry::balanceAfter)
                    .containsExactly(org.assertj.core.groups.Tuple.tuple("CASH", "5000.00"),
                            org.assertj.core.groups.Tuple.tuple("SALARY", "2000.00"));
        }

        @Test
        @DisplayName("a repayment line is not removed by hand")
        void notRemovedByHand() {
            StaffDetail priya = hire("Priya", "31000.00");
            approved(priya, "5000", "2000");
            SalarySlipResponse july = generate(priya, JULY);

            assertThatThrownBy(() -> as(() -> payroll.removeLine(july.id(), loanLines(july).get(0).id())))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Skip this month");
        }

        @Test
        @DisplayName("cancelling a slip gives its instalment back, and reopens a loan it had closed")
        void cancelReopens() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "2000", "2000");
            SalarySlipResponse july = issue(generate(priya, JULY));
            assertThat(loan(loan).status()).isEqualTo(StaffLoanStatus.CLOSED);

            as(() -> payroll.cancel(july.id(), "Wrong month"));

            LoanResponse open = loan(loan);
            assertThat(open.status()).isEqualTo(StaffLoanStatus.APPROVED);
            assertThat(open.remaining()).isEqualTo("2000.00");
            assertThat(loanLines(generate(priya, JULY)).get(0).amount()).isEqualTo("2000.00");
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Repaying by hand")
    class ByHand {

        @Test
        @DisplayName("settling early closes the loan, and a draft that would now take too much cannot be issued")
        void settle() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "5000", "2000");
            SalarySlipResponse july = generate(priya, JULY);

            LoanResponse settled = as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(new BigDecimal("5000"), HANDED_OVER.plusDays(10), PaymentMethod.CASH, null)))
                    .loan();

            assertThat(settled.status()).isEqualTo(StaffLoanStatus.CLOSED);
            assertThat(settled.remaining()).isEqualTo("0.00");
            assertThatThrownBy(() -> issue(july)).hasMessageContaining("has only 0.00 left");
            assertThat(loanLines(generate(priya, JULY))).isEmpty();
            assertThatThrownBy(() -> as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(BigDecimal.ONE, HANDED_OVER, PaymentMethod.CASH, null))))
                    .hasMessageContaining("already repaid");
        }

        @Test
        @DisplayName("never more than is left, and a bank transfer needs a reference")
        void rules() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "5000", "2000");

            assertThatThrownBy(() -> as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(new BigDecimal("6000"), HANDED_OVER, PaymentMethod.CASH, null))))
                    .hasMessageContaining("Only 5000.00 is left");
            assertThatThrownBy(() -> as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(new BigDecimal("1000"), HANDED_OVER, PaymentMethod.BANK_TRANSFER, null))))
                    .hasMessageContaining("reference");

            LoanResponse part = as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(new BigDecimal("1000"), HANDED_OVER, PaymentMethod.CASH, null)))
                    .loan();
            assertThat(part.remaining()).isEqualTo("4000.00");
            assertThat(part.status()).isEqualTo(StaffLoanStatus.APPROVED);
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Repayment receipts")
    class Receipts {

        @Test
        @DisplayName("each repayment by hand gets the next receipt number, listed in the loan's history")
        void numbered() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "5000", "2000");

            LoanRepaymentResponse first = as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(new BigDecimal("1000"), HANDED_OVER, PaymentMethod.CASH, null)));
            LoanRepaymentResponse second = as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(new BigDecimal("500"), HANDED_OVER, PaymentMethod.CASH, null)));

            assertThat(first.receiptNumber()).matches("LR-\\d{4}-000001");
            assertThat(second.receiptNumber()).matches("LR-\\d{4}-000002");
            assertThat(second.loan().remaining()).isEqualTo("3500.00");
            assertThat(as(() -> loans.get(loan.id())).history())
                    .extracting(LoanDetail.Entry::receiptNumber)
                    .containsExactly(first.receiptNumber(), second.receiptNumber());
        }

        @Test
        @DisplayName("the receipt shows the staff member, the loan, the amount in words, who received it and what is left")
        void contents() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "20000", "2000");
            issue(generate(priya, JULY));

            LoanRepaymentResponse paid = as(() -> loans.repay(loan.id(), new LoanRepaymentRequest(
                    new BigDecimal("10000"), HANDED_OVER.plusDays(40), PaymentMethod.BANK_TRANSFER, "NEFT-2002")));
            LoanReceiptPrint receipt = as(() -> loans.receipt(paid.id()));

            assertThat(receipt.receiptNumber()).isEqualTo(paid.receiptNumber());
            assertThat(receipt.school().name()).startsWith("Loans");
            assertThat(receipt.staffName()).isEqualTo("Priya Teacher");
            assertThat(receipt.loanNumber()).isEqualTo(loan.loanNumber());
            assertThat(receipt.amount()).isEqualTo("10000.00");
            assertThat(receipt.amountInWords()).isEqualTo("Rupees Ten Thousand Only");
            assertThat(receipt.method()).isEqualTo(PaymentMethod.BANK_TRANSFER);
            assertThat(receipt.reference()).isEqualTo("NEFT-2002");
            assertThat(receipt.receivedByName()).isEqualTo("Loan Clerk");
            // 20,000 less July's salary deduction (2,000) and this repayment (10,000).
            assertThat(receipt.leftAfter()).isEqualTo("8000.00");
        }

        @Test
        @DisplayName("another school cannot print our receipt; a teacher cannot either")
        void guarded() throws Exception {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse loan = approved(priya, "5000", "2000");
            LoanRepaymentResponse paid = as(() -> loans.repay(loan.id(),
                    new LoanRepaymentRequest(new BigDecimal("1000"), HANDED_OVER, PaymentMethod.CASH, null)));
            Long other = newSchool("Other");

            assertThatThrownBy(() -> in(other, () -> loans.receipt(paid.id())))
                    .isInstanceOf(ResourceNotFoundException.class);
            mvc.perform(get("/api/v1/payroll/loans/repayments/" + paid.id() + "/receipt")
                            .header("Authorization", "Bearer " + token(schoolId, "TEACHER")))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/payroll/loans/repayments/" + paid.id() + "/receipt")
                            .header("Authorization", "Bearer " + token(schoolId, "ACCOUNTANT")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.amountInWords").value("Rupees One Thousand Only"));
        }
    }

    // =====================================================================

    @Nested
    @DisplayName("Isolation and permissions")
    class Isolation {

        @Test
        @DisplayName("another school sees none of our loans")
        void schools() {
            StaffDetail priya = hire("Priya", "31000.00");
            LoanResponse ours = request(priya, "5000", "2000");
            Long other = newSchool("Other");

            assertThat(in(other, () -> loans.list(null))).isEmpty();
            assertThatThrownBy(() -> in(other, () -> loans.get(ours.id())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("an accountant records a loan but cannot approve it; a school admin can; a teacher can do neither")
        void permissions() throws Exception {
            StaffDetail priya = hire("Priya", "31000.00");
            String body = json.writeValueAsString(new CreateLoanRequest(priya.id(), new BigDecimal("5000"),
                    new BigDecimal("1000"), null, JULY, "Medical expenses"));

            mvc.perform(post("/api/v1/payroll/loans").contentType(MediaType.APPLICATION_JSON).content(body)
                            .header("Authorization", "Bearer " + token(schoolId, "TEACHER")))
                    .andExpect(status().isForbidden());

            String created = mvc.perform(post("/api/v1/payroll/loans").contentType(MediaType.APPLICATION_JSON)
                            .content(body).header("Authorization", "Bearer " + token(schoolId, "ACCOUNTANT")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("REQUESTED"))
                    .andReturn().getResponse().getContentAsString();
            String id = json.readTree(created).get("id").asString();
            String approve = json.writeValueAsString(new ApproveLoanRequest(HANDED_OVER, PaymentMethod.CASH, null));

            mvc.perform(post("/api/v1/payroll/loans/" + id + "/approve").contentType(MediaType.APPLICATION_JSON)
                            .content(approve).header("Authorization", "Bearer " + token(schoolId, "ACCOUNTANT")))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/payroll/loans/" + id + "/approve").contentType(MediaType.APPLICATION_JSON)
                            .content(approve).header("Authorization", "Bearer " + token(schoolId, "SCHOOL_ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("APPROVED"));
        }
    }
}

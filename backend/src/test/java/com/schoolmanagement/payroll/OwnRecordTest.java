package com.schoolmanagement.payroll;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.payroll.dto.ApproveLoanRequest;
import com.schoolmanagement.payroll.dto.CreateLoanRequest;
import com.schoolmanagement.payroll.dto.LoanRepaymentRequest;
import com.schoolmanagement.payroll.dto.LoanResponse;
import com.schoolmanagement.payroll.dto.PaySlipRequest;
import com.schoolmanagement.payroll.dto.SalaryMonth;
import com.schoolmanagement.payroll.dto.SalarySlipResponse;
import com.schoolmanagement.payroll.dto.SlipLineRequest;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Nobody acts on their own pay (Phase 16 review, finding 1).
 *
 * <p>Asha is the accountant and also on the payroll; Meena is a school admin,
 * also on the payroll. Each can handle the other's slip and loan, never their
 * own.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Nobody acts on their own pay")
class OwnRecordTest {

    private static final String JULY = "2026-07";
    private static final LocalDate PAID = LocalDate.of(2026, 8, 1);

    @Autowired private PayrollService payroll;
    @Autowired private LoanService loans;
    @Autowired private StaffService staffService;
    @Autowired private StaffRepository staffRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private Long ashaUser;
    private Long meenaUser;
    private StaffDetail asha;
    private StaffDetail meena;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Own " + u, "OW" + u, "ow" + u, premium)).getId();
        });
        ashaUser = user("ACCOUNTANT", "Asha");
        meenaUser = user("SCHOOL_ADMIN", "Meena");
        signInAs(meenaUser);
        asha = hireLinkedTo("Asha", ashaUser);
        meena = hireLinkedTo("Meena", meenaUser);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private Long user(String roleCode, String first) {
        return as(() -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId, first.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), first, "Staff");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
    }

    private void signInAs(Long userId) {
        UserPrincipal principal = UserPrincipal.from(
                as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /** A staff record whose login is this user, as hiring with a login would make. */
    private StaffDetail hireLinkedTo(String first, Long userId) {
        StaffDetail hired = as(() -> staffService.hire(new StaffRequest(
                first, "Staff", Gender.FEMALE, "+919000000001", "Accountant", StaffType.ADMIN,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                null, null, null, new BigDecimal("31000.00"), null)));
        as(() -> {
            var staff = staffRepository.findByUuid(hired.id()).orElseThrow();
            staff.setUser(userRepository.findById(userId).orElseThrow());
            return staffRepository.save(staff);
        });
        return hired;
    }

    private SalarySlipResponse slipOf(StaffDetail staff) {
        return as(() -> payroll.month(JULY)).slips().stream()
                .filter(s -> s.staffId().equals(staff.id())).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("the accountant cannot add a bonus to, issue, or pay their own slip -- but can everyone else's")
    void accountantsOwnSlip() {
        signInAs(ashaUser);
        as(() -> payroll.generate(JULY));
        SalarySlipResponse own = slipOf(asha);
        SalarySlipResponse other = slipOf(meena);
        assertThat(own.yours()).isTrue();
        assertThat(other.yours()).isFalse();

        assertThatThrownBy(() -> as(() -> payroll.addLine(own.id(),
                new SlipLineRequest(SlipLineKind.BONUS, "Festival bonus", new BigDecimal("50000")))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("This is your own salary slip; someone else must change it.");
        assertThatThrownBy(() -> as(() -> payroll.issue(own.id())))
                .hasMessage("This is your own salary slip; someone else must issue it.");
        assertThatThrownBy(() -> as(() -> {
            payroll.deleteDraft(own.id());
            return null;
        })).hasMessageContaining("your own salary slip");

        as(() -> payroll.addLine(other.id(),
                new SlipLineRequest(SlipLineKind.BONUS, "Festival bonus", new BigDecimal("2000"))));
        assertThat(as(() -> payroll.issue(other.id())).status()).isEqualTo(SalarySlipStatus.ISSUED);

        // The admin issues the accountant's slip; the accountant still cannot pay it.
        signInAs(meenaUser);
        as(() -> payroll.issue(own.id()));
        signInAs(ashaUser);
        assertThatThrownBy(() -> as(() -> payroll.pay(own.id(),
                new PaySlipRequest(PAID, PaymentMethod.CASH, null))))
                .hasMessageContaining("your own salary slip");
        assertThatThrownBy(() -> as(() -> payroll.cancel(own.id(), "Mistake")))
                .hasMessageContaining("your own salary slip");
    }

    @Test
    @DisplayName("issue all leaves your own draft for someone else")
    void issueAllSkipsOwn() {
        signInAs(ashaUser);
        as(() -> payroll.generate(JULY));

        SalaryMonth month = as(() -> payroll.issueAll(JULY));

        assertThat(slipOf(asha).status()).isEqualTo(SalarySlipStatus.DRAFT);
        assertThat(slipOf(meena).status()).isEqualTo(SalarySlipStatus.ISSUED);
        assertThat(month.totals().drafts()).isEqualTo(1);
    }

    @Test
    @DisplayName("not even a school admin approves their own loan; another admin can")
    void adminsOwnLoan() {
        signInAs(meenaUser);
        LoanResponse own = as(() -> loans.request(new CreateLoanRequest(meena.id(), new BigDecimal("10000"),
                new BigDecimal("1000"), null, JULY, "Medical expenses")));
        assertThat(own.yours()).isTrue();

        assertThatThrownBy(() -> as(() -> loans.approve(own.id(),
                new ApproveLoanRequest(PAID, PaymentMethod.CASH, null))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("This is your own loan; someone else must approve it.");
        assertThatThrownBy(() -> as(() -> loans.reject(own.id(), "No")))
                .hasMessageContaining("your own loan");

        signInAs(user("SCHOOL_ADMIN", "Ravi"));
        LoanResponse approved = as(() -> loans.approve(own.id(), new ApproveLoanRequest(PAID, PaymentMethod.CASH, null)));
        assertThat(approved.status()).isEqualTo(StaffLoanStatus.APPROVED);
        assertThat(approved.yours()).isFalse();
    }

    @Test
    @DisplayName("the accountant cannot record a repayment on their own loan, which would close it with no money paid")
    void noFakeRepayment() {
        signInAs(meenaUser);
        LoanResponse loan = as(() -> loans.request(new CreateLoanRequest(asha.id(), new BigDecimal("10000"),
                new BigDecimal("1000"), null, JULY, "Two-wheeler")));
        as(() -> loans.approve(loan.id(), new ApproveLoanRequest(PAID, PaymentMethod.CASH, null)));

        signInAs(ashaUser);
        assertThatThrownBy(() -> as(() -> loans.repay(loan.id(),
                new LoanRepaymentRequest(new BigDecimal("10000"), PAID, PaymentMethod.CASH, null))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("This is your own loan; someone else must record a repayment on it.");
        assertThat(as(() -> loans.get(loan.id())).loan().remaining()).isEqualTo("10000.00");

        signInAs(meenaUser);
        assertThat(as(() -> loans.repay(loan.id(),
                new LoanRepaymentRequest(new BigDecimal("1000"), PAID, PaymentMethod.CASH, null))).loan().remaining())
                .isEqualTo("9000.00");
    }
}

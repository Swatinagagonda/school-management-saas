package com.schoolmanagement.payroll;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.me.MyStaffRecordsController;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.payroll.dto.SalarySlipResponse;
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
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * My salary slips and My ID card (owner, 2026-11-18): a staff member sees
 * only their own issued and paid slips, never a draft and never anyone
 * else's; someone with no staff record gets "not found".
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("A staff member's own slips and ID card")
class MyStaffRecordsTest {

    private static final String JULY = "2026-07";

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private PayrollService payroll;
    @Autowired private MyStaffRecordsController mine;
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
    private Long parentUser;
    private StaffDetail asha;
    private StaffDetail meena;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Mine " + u, "MN" + u, "mn" + u, premium)).getId();
        });
        ashaUser = user("TEACHER", "Asha");
        meenaUser = user("SCHOOL_ADMIN", "Meena");
        parentUser = user("PARENT", "Lata");
        signInAs(meenaUser);
        asha = hireLinkedTo("Asha", ashaUser);
        meena = hireLinkedTo("Meena", meenaUser);
        // July: Meena issues Asha's slip; Meena's own stays a draft (nobody issues their own).
        as(() -> payroll.generate(JULY));
        as(() -> payroll.issue(slipOf(asha).id()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("each person sees only their own issued slips; a draft is never shown")
    void ownIssuedSlipsOnly() {
        List<SalarySlipResponse> ashas = as(() -> mine.mySalarySlips(principal(ashaUser)).getBody());
        assertThat(ashas).extracting(SalarySlipResponse::staffId).containsOnly(asha.id());
        assertThat(ashas).extracting(SalarySlipResponse::status).containsExactly(SalarySlipStatus.ISSUED);
        // Meena's slip is still a draft: hers reads as empty, and Asha's never appears.
        assertThat(as(() -> mine.mySalarySlips(principal(meenaUser)).getBody())).isEmpty();
    }

    @Test
    @DisplayName("works as a real request does: the school set, no transaction around the call")
    void asARealRequest() {
        // A request has its school set by the security filter but no transaction of its own; the
        // endpoint must open one, or the school's row-level lock hides the staff record (2026-11-18).
        UserPrincipal ashaPrincipal = principal(ashaUser);
        List<SalarySlipResponse> ashas = TenantContext.runAs(schoolId, () -> mine.mySalarySlips(ashaPrincipal).getBody());
        assertThat(ashas).extracting(SalarySlipResponse::staffId).containsOnly(asha.id());
    }

    @Test
    @DisplayName("printing works for one's own issued slip, and is 'not found' for anyone else's or a draft")
    void printOnlyOwn() {
        UUID ashasSlip = slipOf(asha).id();
        UUID meenasDraft = slipOf(meena).id();
        assertThat(as(() -> mine.printMySalarySlip(principal(ashaUser), ashasSlip).getBody())).isNotNull();
        assertThatThrownBy(() -> as(() -> mine.printMySalarySlip(principal(meenaUser), ashasSlip)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> as(() -> mine.printMySalarySlip(principal(meenaUser), meenasDraft)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("someone with no staff record, like a parent, gets 'not found' for slips and the ID card")
    void noStaffRecord() {
        assertThatThrownBy(() -> as(() -> mine.mySalarySlips(principal(parentUser))))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> as(() -> mine.myIdCard(principal(parentUser))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("a staff member gets their own ID card as a PDF")
    void ownIdCard() {
        byte[] pdf = as(() -> mine.myIdCard(principal(ashaUser)).getBody());
        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    // ------------------------------------------------------------------ fixtures

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private Long user(String roleCode, String first) {
        return as(() -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId, first.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), first, "Staff");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
    }

    private UserPrincipal principal(Long userId) {
        return UserPrincipal.from(as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
    }

    private void signInAs(Long userId) {
        UserPrincipal principal = principal(userId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /** A staff record whose login is this user, as hiring with a login would make. */
    private StaffDetail hireLinkedTo(String first, Long userId) {
        StaffDetail hired = as(() -> staffService.hire(new StaffRequest(
                first, "Staff", Gender.FEMALE, "+919000000001", "Teacher", StaffType.TEACHING,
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
}

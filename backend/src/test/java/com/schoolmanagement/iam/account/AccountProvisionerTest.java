package com.schoolmanagement.iam.account;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The shared provisioner and its two allow-lists.
 *
 * <p>Staff hiring and portal provisioning both create accounts through
 * {@link AccountProvisioner}; these tests pin the rules they share -- above
 * all that neither path can grant a role the other owns, and that neither can
 * grant {@code SUPER_ADMIN}.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Account provisioning")
class AccountProvisionerTest {

    private static final String PASSWORD = "InitialPass12345";

    @Autowired private AccountProvisioner provisioner;
    @Autowired private UserRepository userRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @BeforeEach
    void createSchool() {
        schoolId = newSchool();
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    // =====================================================================
    // The allow-lists themselves
    // =====================================================================

    /**
     * Deliberately exact, so adding a role to the list is a decision somebody
     * makes rather than something that happens. It caught V31: PRINCIPAL and
     * OFFICE_CLERK were added here, and this test failed until the change was
     * stated as intended.
     */
    @Test
    @DisplayName("the staff list is exactly the six staff roles")
    void staffList() {
        assertThat(RoleAllowList.STAFF.roleCodes())
                .containsExactlyInAnyOrder("SCHOOL_ADMIN", "PRINCIPAL", "TEACHER",
                        "ACCOUNTANT", "OFFICE_CLERK", "STAFF");
    }

    @Test
    @DisplayName("the portal list is exactly PARENT and STUDENT")
    void portalList() {
        assertThat(RoleAllowList.PORTAL.roleCodes()).containsExactlyInAnyOrder("PARENT", "STUDENT");
    }

    @Test
    @DisplayName("the two lists share no role, and neither holds SUPER_ADMIN")
    void listsAreDisjoint() {
        assertThat(RoleAllowList.STAFF.roleCodes()).doesNotContainAnyElementsOf(RoleAllowList.PORTAL.roleCodes());
        assertThat(RoleAllowList.STAFF.permits("SUPER_ADMIN")).isFalse();
        assertThat(RoleAllowList.PORTAL.permits("SUPER_ADMIN")).isFalse();
        assertThat(RoleAllowList.PORTAL.permits(null)).isFalse();
    }

    // =====================================================================
    // Privilege escalation
    // =====================================================================

    @ParameterizedTest(name = "the portal path refuses {0}")
    @ValueSource(strings = {"SCHOOL_ADMIN", "TEACHER", "ACCOUNTANT", "STAFF", "SUPER_ADMIN", "parent", " PARENT", ""})
    @DisplayName("portal provisioning cannot create a staff or platform account")
    void portalPathRefusesOtherRoles(String roleCode) {
        String email = email("escalate");

        assertThatThrownBy(() -> inSchool(() -> provisioner.createAccount(
                RoleAllowList.PORTAL, roleCode, email, PASSWORD, "Esc", "Alate")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot be granted");

        assertThat(accountFor(email)).isEmpty();
    }

    @ParameterizedTest(name = "the staff path refuses {0}")
    @ValueSource(strings = {"PARENT", "STUDENT", "SUPER_ADMIN"})
    @DisplayName("staff provisioning cannot create a portal or platform account")
    void staffPathRefusesOtherRoles(String roleCode) {
        String email = email("escalate");

        assertThatThrownBy(() -> inSchool(() -> provisioner.createAccount(
                RoleAllowList.STAFF, roleCode, email, PASSWORD, "Esc", "Alate")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot be granted");

        assertThat(accountFor(email)).isEmpty();
    }

    @Test
    @DisplayName("granting a role to an existing account follows the same list")
    void grantFollowsTheList() {
        Long userId = inSchool(() -> provisioner.createAccount(
                RoleAllowList.STAFF, "TEACHER", email("teacher"), PASSWORD, "T", "Eacher").getId());

        assertThatThrownBy(() -> inSchool(() -> provisioner.grantRole(RoleAllowList.PORTAL,
                userRepository.findById(userId).orElseThrow(), "SCHOOL_ADMIN")))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(inSchool(() -> userRepository.findById(userId).orElseThrow().roleCodes()))
                .containsExactly("TEACHER");
    }

    // =====================================================================
    // What an account is created with
    // =====================================================================

    @Test
    @DisplayName("an account belongs to the caller's school, holds one system role, and must change its password")
    void createdAccount() {
        String email = "Mixed.Case+" + UUID.randomUUID().toString().substring(0, 8) + "@Portal.Test";

        inSchool(() -> provisioner.createAccount(RoleAllowList.PORTAL, "PARENT", email, PASSWORD, "Amina", "Khan"));

        User user = accountFor(email).orElseThrow();
        assertThat(user.getSchoolId()).isEqualTo(schoolId);
        assertThat(user.getEmail()).isEqualTo(email.toLowerCase());
        assertThat(user.isMustChangePassword()).isTrue();
        assertThat(user.getPasswordHash()).startsWith("$2a$12$").isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(user.fullName()).isEqualTo("Amina Khan");

        List<Role> roles = List.copyOf(user.getRoles());
        assertThat(roles).hasSize(1);
        assertThat(roles.getFirst().getCode()).isEqualTo("PARENT");
        assertThat(roles.getFirst().getSchoolId()).as("a system role, not a school-made one").isNull();
    }

    @Test
    @DisplayName("an email already used in the school is refused, whatever its case")
    void duplicateEmail() {
        String email = email("dup");
        inSchool(() -> provisioner.createAccount(RoleAllowList.STAFF, "TEACHER", email, PASSWORD, "A", "B"));

        assertThatThrownBy(() -> inSchool(() -> provisioner.createAccount(
                RoleAllowList.PORTAL, "PARENT", email.toUpperCase(), PASSWORD, "C", "D")))
                .isInstanceOf(DuplicateResourceException.class);
    }

    // =====================================================================
    // Tenancy and transactions
    // =====================================================================

    @Test
    @DisplayName("an account from another school cannot be given a role")
    void grantRefusesAnotherSchool() {
        Long otherSchool = newSchool();
        Long foreign = TenantContext.runAs(otherSchool, () -> transactionTemplate.execute(status ->
                provisioner.createAccount(RoleAllowList.STAFF, "TEACHER", email("foreign"),
                        PASSWORD, "F", "Oreign").getId()));

        assertThatThrownBy(() -> inSchool(() -> provisioner.grantRole(RoleAllowList.PORTAL,
                userRepository.findById(foreign).orElseThrow(), "PARENT")))
                .isInstanceOf(ResourceNotFoundException.class);

        Set<String> roles = TenantContext.runAs(otherSchool, () -> transactionTemplate.execute(status ->
                Set.copyOf(userRepository.findById(foreign).orElseThrow().roleCodes())));
        assertThat(roles).containsExactly("TEACHER");
    }

    @Test
    @DisplayName("provisioning outside a tenant fails rather than creating a school-less account")
    void requiresTenant() {
        assertThatThrownBy(() -> transactionTemplate.execute(status -> provisioner.createAccount(
                RoleAllowList.PORTAL, "PARENT", email("nobody"), PASSWORD, "N", "O")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("provisioning outside a transaction fails rather than leaving an orphan account")
    void requiresTransaction() {
        String email = email("orphan");
        assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> provisioner.createAccount(
                RoleAllowList.PORTAL, "PARENT", email, PASSWORD, "O", "Rphan")))
                .isInstanceOf(IllegalTransactionStateException.class);
        assertThat(accountFor(email)).isEmpty();
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private <T> T inSchool(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> action.get()));
    }

    private Optional<User> accountFor(String email) {
        return transactionTemplate.execute(status -> userRepository.findByEmailAndSchoolId(email, schoolId));
    }

    private Long newSchool() {
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Provision " + u, "PV" + u, "pv" + u, premium)).getId();
        });
    }

    private static String email(String local) {
        return local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@provision.test";
    }
}

package com.schoolmanagement.iam;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pins what each system role may do in the portal (portal phase P1).
 *
 * <p>Read from the seeded catalogue rather than from constants in this file:
 * V14 is what production runs, so V14 is what has to be right. A grant that
 * drifted -- a portal role quietly picking up a staff permission, an
 * administrator quietly picking up a portal-user one -- fails here by name.
 *
 * <p>The grants are inert when this phase lands. No endpoint checks a portal
 * permission yet and no user holds PARENT or STUDENT, so this test is what
 * stands between the matrix and the day those endpoints arrive.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Portal role and permission grants")
class RolePermissionGuardTest {

    private static final Set<String> PORTAL_PERMISSIONS =
            Set.of("portal:parent", "portal:student", "portal:fees", "portal:manage");

    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private StaffService staffService;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // The matrix
    // =====================================================================

    @Test
    @DisplayName("PARENT holds exactly portal:parent and portal:fees")
    void parentGrants() {
        assertThat(permissionsOf("PARENT"))
                .containsExactlyInAnyOrder("portal:parent", "portal:fees");
    }

    @Test
    @DisplayName("STUDENT holds exactly portal:student, and cannot see fees")
    void studentGrants() {
        // Parents see fees; students do not, in this version (decision D1).
        assertThat(permissionsOf("STUDENT")).containsExactly("portal:student");
    }

    @Test
    @DisplayName("no portal role can read the staff notice board")
    void portalRolesCannotReadTheNoticeBoard() {
        // The board serves every current notice without filtering by
        // audience. That is safe only while every holder of notice:read is
        // staff; a parent holding it would read staff-only notices.
        assertThat(permissionsOf("PARENT")).doesNotContain("notice:read");
        assertThat(permissionsOf("STUDENT")).doesNotContain("notice:read");
    }

    @Test
    @DisplayName("SCHOOL_ADMIN can manage portal access but is not itself a portal user")
    void schoolAdminGrants() {
        Set<String> admin = permissionsOf("SCHOOL_ADMIN");

        // Granted explicitly by V14: V3's "everything but platform:manage"
        // was a one-off insert, so later permissions are not inherited.
        assertThat(admin).contains("portal:manage");
        // An admin has no guardian or student row. Holding these would let an
        // admin token through the portal's gate with only the portal's own
        // lookup left to refuse it.
        assertThat(admin).doesNotContain("portal:parent", "portal:student", "portal:fees");
    }

    @ParameterizedTest(name = "{0} holds no portal permission")
    @ValueSource(strings = {"TEACHER", "ACCOUNTANT", "STAFF", "SUPER_ADMIN"})
    @DisplayName("staff and platform roles hold no portal permission at all")
    void otherRolesHaveNoPortalPermission(String roleCode) {
        assertThat(permissionsOf(roleCode)).doesNotContainAnyElementsOf(PORTAL_PERMISSIONS);
    }

    @ParameterizedTest(name = "{0} is a system role")
    @ValueSource(strings = {"PARENT", "STUDENT"})
    @DisplayName("the portal roles are system roles, shared by every school")
    void portalRolesAreSystemRoles(String roleCode) {
        Role role = as(() -> roleRepository.findSystemRoleByCode(roleCode).orElseThrow());

        // One row serves every school, so one migration granted it everywhere
        // and no per-school backfill was needed.
        assertThat(role.getSchoolId()).isNull();
        assertThat(role.isSystem()).isTrue();
    }

    // =====================================================================
    // The staff path cannot mint a portal account
    // =====================================================================

    @ParameterizedTest(name = "hiring with role {0} is refused")
    @ValueSource(strings = {"PARENT", "STUDENT"})
    @DisplayName("staff hiring cannot grant a portal role")
    void staffHiringCannotGrantAPortalRole(String roleCode) {
        Long schoolId = newSchool();
        signInAsSchoolAdmin(schoolId);
        String email = "portal-probe+" + UUID.randomUUID().toString().substring(0, 8)
                + "@school.test";

        // The roles first exist in this phase, so this is the phase that has
        // to prove the existing allow-list keeps them out of the staff path.
        assertThatThrownBy(() -> TenantContext.runAs(schoolId, () ->
                transactionTemplate.execute(status -> staffService.hire(teacherRequest(email, roleCode)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot be granted");

        // And the refusal left no account behind.
        Optional<User> leftBehind = TenantContext.runAs(schoolId, () ->
                transactionTemplate.execute(status ->
                        userRepository.findByEmailAndSchoolId(email, schoolId)));
        assertThat(leftBehind).isEmpty();
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Set<String> permissionsOf(String roleCode) {
        // permissionCodes() walks a LAZY collection, so it is read inside a
        // transaction and copied out.
        return as(() -> roleRepository.findSystemRoleByCode(roleCode)
                .orElseThrow(() -> new AssertionError("System role missing: " + roleCode))
                .permissionCodes()
                .stream()
                .collect(Collectors.toUnmodifiableSet()));
    }

    private <T> T as(Supplier<T> action) {
        return transactionTemplate.execute(status -> action.get());
    }

    private Long newSchool() {
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(
                    new School("Grants " + u, "GR" + u, "gr" + u, premium)).getId();
        });
    }

    private void signInAsSchoolAdmin(Long schoolId) {
        Long userId = TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            Role role = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow();
            User user = new User(schoolId,
                    "admin+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Test", "SCHOOL_ADMIN");
            user.addRole(role);
            return userRepository.save(user).getId();
        }));

        User loaded = TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status ->
                userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        UserPrincipal principal = UserPrincipal.from(loaded);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
    }

    private StaffRequest teacherRequest(String email, String roleCode) {
        return new StaffRequest(
                "Probe", "Teacher", Gender.FEMALE, "+923001234567", "Teacher",
                StaffType.TEACHING, LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20),
                null, null, null, null, null, "Mathematics", "MSc", 8,
                new BigDecimal("75000.00"),
                new CreateLoginRequest(email, "ProbePass12345", roleCode));
    }
}

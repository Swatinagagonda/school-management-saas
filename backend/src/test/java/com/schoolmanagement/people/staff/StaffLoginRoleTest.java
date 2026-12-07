package com.schoolmanagement.people.staff;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.account.AccountProvisioner;
import com.schoolmanagement.iam.account.RoleAllowList;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Changing a staff member's sign-in role.
 *
 * <p>Each test gets a new school whose founding admin -- like a real school's,
 * an account with no staff record -- is signed in, and a teacher with a login.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff sign-in role")
class StaffLoginRoleTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private StaffLoginRoleService roles;
    @Autowired private StaffService staffService;
    @Autowired private StaffRepository staffRepository;
    @Autowired private AccountProvisioner accountProvisioner;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private ObjectMapper json;

    private static final String PASSWORD = "TeacherPass12345";

    private Long schoolId;
    private Long founderId;
    /** Since 2026-12-07 only the principal gives or changes the Principal or Admin role. */
    private Long principalId;
    private StaffDetail teacher;

    @BeforeEach
    void setUp() {
        schoolId = newSchool();
        founderId = newUser(schoolId, "SCHOOL_ADMIN");
        principalId = newUser(schoolId, "PRINCIPAL");
        signInAs(founderId);
        teacher = hire("Priya", "TEACHER");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ---------------------------------------------------------------- change

    @Test
    @DisplayName("the role is swapped, and the change is in the audit log: who, whose, from what, to what")
    void change() {
        StaffDetail after = in(() -> roles.changeRole(teacher.id(), "OFFICE_CLERK"));

        assertThat(after.roles()).containsExactly("OFFICE_CLERK");
        User user = loginOf(teacher);
        assertThat(user.roleCodes()).containsExactly("OFFICE_CLERK");

        List<Object[]> rows = auditRows(user);
        assertThat(rows).hasSize(1);
        Object[] row = rows.getFirst();
        assertThat(row[0]).isEqualTo(AuditLogService.ROLE_CHANGED);
        assertThat(((Number) row[1]).longValue()).isEqualTo(founderId);
        assertThat(json.readTree(row[2].toString()).get("roles").toString()).isEqualTo("[\"TEACHER\"]");
        assertThat(json.readTree(row[3].toString()).get("roles").toString()).isEqualTo("[\"OFFICE_CLERK\"]");
        assertThat(json.readTree(row[3].toString()).get("staffId").asString()).isEqualTo(teacher.id().toString());
    }

    @Test
    @DisplayName("a teacher who is also a parent keeps the parent role")
    void keepsPortalRole() {
        in(() -> accountProvisioner.grantRole(RoleAllowList.PORTAL, loginOf(teacher), "PARENT"));

        in(() -> roles.changeRole(teacher.id(), "ACCOUNTANT"));

        assertThat(loginOf(teacher).roleCodes()).containsExactlyInAnyOrder("ACCOUNTANT", "PARENT");
    }

    @Test
    @DisplayName("the dropdown offers exactly the allow-list, most common first, named as the database names them")
    void grantable() {
        // An admin no longer offers the Principal or Admin role (owner, 2026-12-07); the principal does.
        assertThat(in(() -> roles.grantableRoles())).extracting(r -> r.code())
                .containsExactly("TEACHER", "ACCOUNTANT", "OFFICE_CLERK", "STAFF");
        signInAs(principalId);
        var list = in(() -> roles.grantableRoles());
        assertThat(list).extracting(r -> r.code())
                .containsExactly("TEACHER", "ACCOUNTANT", "OFFICE_CLERK", "PRINCIPAL", "SCHOOL_ADMIN", "STAFF");
        assertThat(list).allSatisfy(r -> assertThat(r.name()).isNotBlank());
    }

    // -------------------------------------------------------------- refused

    @Test
    @DisplayName("refused: a role off the list, your own role, the role already held, a staff member with no login")
    void refusals() {
        assertRefused(teacher.id(), "SUPER_ADMIN", "cannot be given");
        assertRefused(teacher.id(), "PARENT", "cannot be given");
        assertRefused(teacher.id(), "TEACHER", "already");

        signInAs(principalId);
        StaffDetail self = hire("Anil", "SCHOOL_ADMIN");
        signInAs(loginOf(self).getId());
        assertRefused(self.id(), "TEACHER", "your own role");

        StaffDetail noLogin = in(() -> staffService.hire(staffRequest("Ravi", null)));
        assertRefused(noLogin.id(), "TEACHER", "no sign-in account");

        // Nothing refused left a trace.
        assertThat(loginOf(teacher).roleCodes()).containsExactly("TEACHER");
        assertThat(auditRows(loginOf(teacher))).isEmpty();
    }

    @Test
    @DisplayName("the last school admin who can sign in cannot be demoted; a suspended admin does not count, a locked-out one does")
    void lastAdmin() {
        signInAs(principalId);
        StaffDetail head = hire("Anil", "SCHOOL_ADMIN");
        setStatus(founderId, UserStatus.SUSPENDED);

        assertRefused(head.id(), "PRINCIPAL", "only school admin who can sign in");
        assertThat(loginOf(head).roleCodes()).containsExactly("SCHOOL_ADMIN");

        // Locked after wrong passwords: that clears by itself, so it still counts.
        setStatus(founderId, UserStatus.LOCKED);
        in(() -> roles.changeRole(head.id(), "PRINCIPAL"));
        assertThat(loginOf(head).roleCodes()).containsExactly("PRINCIPAL");
    }

    @Test
    @DisplayName("the last two admins demoted at the same moment: one change wins, the school keeps an admin")
    void demotingEachOther() throws Exception {
        // Since 2026-12-07 only the principal changes an admin's role, so the principal does both at once.
        signInAs(principalId);
        StaffDetail anil = hire("Anil", "SCHOOL_ADMIN");
        StaffDetail bina = hire("Bina", "SCHOOL_ADMIN");
        setStatus(founderId, UserStatus.SUSPENDED);
        Long anilUser = principalId;
        Long binaUser = principalId;

        CountDownLatch start = new CountDownLatch(1);
        List<String> outcomes = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> done = List.of(
                    pool.submit(() -> demote(start, anilUser, bina.id(), outcomes)),
                    pool.submit(() -> demote(start, binaUser, anil.id(), outcomes)));
            start.countDown();
            for (Future<?> f : done) {
                f.get(60, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(outcomes).containsExactlyInAnyOrder("changed", "refused");
        long admins = List.of(loginOf(anil), loginOf(bina)).stream()
                .filter(u -> u.roleCodes().contains("SCHOOL_ADMIN")).count();
        assertThat(admins).isEqualTo(1);
    }

    private void demote(CountDownLatch start, Long actor, UUID target, List<String> outcomes) {
        try {
            start.await();
            signInAs(actor);
            in(() -> roles.changeRole(target, "TEACHER"));
            outcomes.add("changed");
        } catch (BusinessRuleException e) {
            outcomes.add("refused");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            SecurityContextHolder.clearContext();
            TenantContext.clear();
        }
    }

    // ------------------------------------------------------------ the audit log

    @Test
    @DisplayName("the audit log is append-only: the application can neither change nor remove an entry")
    void appendOnly() {
        in(() -> roles.changeRole(teacher.id(), "STAFF"));

        for (String sql : List.of("UPDATE audit_log SET action = 'FORGED'", "DELETE FROM audit_log")) {
            assertThatThrownBy(() -> in(() -> entityManager.createNativeQuery(sql).executeUpdate()))
                    .as(sql)
                    .rootCause()
                    .hasMessageContaining("permission denied");
        }
        assertThat(auditRows(loginOf(teacher))).hasSize(1);
    }

    // ------------------------------------------------------------------ HTTP

    @Test
    @DisplayName("over HTTP: only a school admin may change a role; the person is signed out; a bad role is a 400")
    void http() throws Exception {
        String path = "/api/v1/staff/" + teacher.id() + "/login-role";
        String body = "{\"roleCode\":\"OFFICE_CLERK\"}";

        // The principal manages sign-in accounts since V77 (owner, 2026-12-06).
        for (String role : List.of("OFFICE_CLERK", "TEACHER", "ACCOUNTANT")) {
            assertThat(status(put(path).contentType("application/json").content(body), token(schoolId, role)))
                    .as(role).isEqualTo(403);
        }
        String admin = tokenOf(founderId);
        assertThat(status(put(path).contentType("application/json").content("{\"roleCode\":\"SUPER_ADMIN\"}"), admin))
                .isEqualTo(400);

        // The teacher is signed in somewhere.
        String session = signIn(teacher.loginEmail());

        assertThat(status(put(path).contentType("application/json").content(body), admin)).isEqualTo(200);

        // That session is over; signing in again gives the new role.
        assertThat(refresh(session)).isEqualTo(401);
        String fresh = signIn(teacher.loginEmail());
        assertThat(refresh(fresh)).isEqualTo(200);
        assertThat(loginOf(teacher).roleCodes()).containsExactly("OFFICE_CLERK");
    }

    @Test
    @DisplayName("over HTTP: another school gets 404; the role list is for those who hire or manage logins")
    void otherSchoolAndList() throws Exception {
        Long other = newSchool();
        String otherAdmin = token(other, "SCHOOL_ADMIN");
        assertThat(status(put("/api/v1/staff/" + teacher.id() + "/login-role").contentType("application/json")
                .content("{\"roleCode\":\"STAFF\"}"), otherAdmin)).isEqualTo(404);
        assertThat(loginOf(teacher).roleCodes()).containsExactly("TEACHER");

        assertThat(status(get("/api/v1/staff/grantable-roles"), tokenOf(founderId))).isEqualTo(200);
        assertThat(status(get("/api/v1/staff/grantable-roles"), token(schoolId, "TEACHER"))).isEqualTo(403);
    }

    // -------------------------------------------------------------- helpers

    private void assertRefused(UUID staffId, String roleCode, String message) {
        assertThatThrownBy(() -> in(() -> roles.changeRole(staffId, roleCode)))
                .as(roleCode)
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining(message);
    }

    private StaffDetail hire(String first, String roleCode) {
        String email = first.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";
        return in(() -> staffService.hire(staffRequest(first, new CreateLoginRequest(email, PASSWORD, roleCode))));
    }

    private static StaffRequest staffRequest(String first, CreateLoginRequest login) {
        return new StaffRequest(first, "Nair", Gender.FEMALE, "+919000000001", "Teacher", StaffType.TEACHING,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, new BigDecimal("30000.00"), login);
    }

    private User loginOf(StaffDetail staff) {
        return in(() -> {
            User user = staffRepository.findByUuid(staff.id()).orElseThrow().getUser();
            user.roleCodes();
            return user;
        });
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> auditRows(User user) {
        return in(() -> entityManager.createNativeQuery("""
                        SELECT action, user_id, old_value::text, new_value::text
                          FROM audit_log WHERE entity_type = 'USER' AND entity_id = :id ORDER BY id
                        """)
                .setParameter("id", user.getUuid().toString())
                .getResultList());
    }

    private void setStatus(Long userId, UserStatus status) {
        in(() -> {
            User user = userRepository.findById(userId).orElseThrow();
            user.setStatus(status);
            return userRepository.save(user);
        });
    }

    private String signIn(String email) throws Exception {
        String reply = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD)))
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(reply);
        return node.get("refreshToken").asString();
    }

    private int refresh(String refreshToken) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType("application/json")
                        .content("{\"refreshToken\":\"%s\"}".formatted(refreshToken)))
                .andReturn().getResponse().getStatus();
    }

    private int status(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token)
            throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse().getStatus();
    }

    private Long newSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Role School " + u, "RS" + u, "rs" + u, premium)).getId();
        });
    }

    private <T> T in(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private void signInAs(Long userId) {
        UserPrincipal principal = UserPrincipal.from(TenantContext.runAs(schoolId,
                () -> transactionTemplate.execute(s -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow())));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private String token(Long school, String roleCode) {
        return tokenOf(newUser(school, roleCode));
    }

    private String tokenOf(Long userId) {
        // Inside the transaction: the roles are a lazy collection.
        return transactionTemplate.execute(s -> {
            User user = userRepository.findById(userId).orElseThrow();
            return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        });
    }

    private Long newUser(Long school, String roleCode) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Role", "Tester");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        }));
    }
}

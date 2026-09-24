package com.schoolmanagement.portal.account;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.AudienceResolver;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.token.RefreshToken;
import com.schoolmanagement.iam.token.RefreshTokenRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import com.schoolmanagement.portal.account.dto.CreateParentAccountRequest;
import com.schoolmanagement.portal.account.dto.CreateStudentAccountRequest;
import com.schoolmanagement.portal.account.dto.PortalAccountView;
import com.schoolmanagement.portal.account.dto.PortalAccountsResponse;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Portal account administration, through the real service, against real
 * PostgreSQL with row-level security live.
 *
 * <p>Every account here is created through {@link PortalAccountService} --
 * the SQL shortcuts in {@link PortalFixture} are used only for the state a
 * test starts from, never for the thing under test.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Portal accounts")
class PortalAccountServiceTest {

    private static final String PASSWORD = "PortalStart12345";

    @Autowired private PortalAccountService service;
    @Autowired private AudienceResolver audiences;
    @Autowired private StudentService studentService;
    @Autowired private UserRepository userRepository;
    @Autowired private GuardianRepository guardianRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private StudentGuardianRepository linkRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ApplicationContext context;

    private PortalFixture fixture;
    private SchoolRef school;
    private StudentRef child;
    private GuardianRef mother;

    @BeforeEach
    void setUp() {
        fixture = new PortalFixture(context);
        school = fixture.school("Accounts");
        child = fixture.enrolled(school, "Ayesha", school.sectionA());
        mother = fixture.guardianOf(school, child, "Mother");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // Parent accounts
    // =====================================================================

    @Nested
    @DisplayName("parent accounts")
    class ParentAccounts {

        @Test
        @DisplayName("a new login is linked to the guardian, holds only PARENT, and must change its password")
        void createsParentLogin() {
            String email = email("mother");
            PortalAccountView view = fixture.as(school, () ->
                    service.createParentAccount(mother.uuid(), newLogin(email)));

            assertThat(view.email()).isEqualTo(email);
            assertThat(view.mustChangePassword()).isTrue();
            assertThat(view.alsoStaff()).isFalse();

            User account = linkedAccountOf(mother);
            assertThat(account.getEmail()).isEqualTo(email);
            assertThat(account.getSchoolId()).isEqualTo(school.id());
            assertThat(account.roleCodes()).containsExactly("PARENT");
            assertThat(account.isMustChangePassword()).isTrue();
            assertThat(account.fullName()).isEqualTo("Mother Parent");
        }

        @Test
        @DisplayName("creating a login turns on access to no child, not even a sibling")
        void createsNoAccess() {
            StudentRef sibling = fixture.enrolled(school, "Bilal", school.sectionB());
            Long siblingLink = fixture.alsoGuardianOf(school, mother, sibling);

            fixture.as(school, () -> service.createParentAccount(mother.uuid(), newLogin(email("mother"))));

            assertThat(portalAccess(mother.linkId())).isFalse();
            assertThat(portalAccess(siblingLink)).isFalse();
            assertThat(fixture.as(school, () -> audiences.guardiansOf(List.of(child.id(), sibling.id())))
                    .isEmpty()).as("a login with no enabled child is told nothing").isTrue();
        }

        @Test
        @DisplayName("a guardian who already has a login cannot be given another")
        void guardianAlreadyLinked() {
            fixture.as(school, () -> service.createParentAccount(mother.uuid(), newLogin(email("first"))));
            String second = email("second");

            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.createParentAccount(mother.uuid(), newLogin(second))))
                    .isInstanceOf(DuplicateResourceException.class);
            assertThat(accountExists(second)).isFalse();
        }

        @Test
        @DisplayName("an email already used in the school is refused unless the login is shared on purpose")
        void duplicateEmail() {
            Long teacher = fixture.teacher(school, "Sana");
            String taken = fixture.emailOf(school, teacher);

            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.createParentAccount(mother.uuid(), newLogin(taken))))
                    .isInstanceOf(DuplicateResourceException.class);

            assertThat(linkedAccountOrNull(mother)).isNull();
            assertThat(rolesOf(teacher)).containsExactly("TEACHER");
        }

        @Test
        @DisplayName("an archived guardian cannot be given a login")
        void archivedGuardian() {
            fixture.archiveGuardian(school, mother);

            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.createParentAccount(mother.uuid(), newLogin(email("gone")))))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // =====================================================================
    // Teacher-parents (D2)
    // =====================================================================

    @Nested
    @DisplayName("a teacher who is also a parent")
    class TeacherParent {

        @Test
        @DisplayName("shares one login holding both roles; the password is left alone")
        void sharesTheStaffLogin() {
            Long teacher = fixture.teacher(school, "Sana");
            String email = fixture.emailOf(school, teacher);
            String hashBefore = user(teacher).getPasswordHash();
            boolean flagBefore = user(teacher).isMustChangePassword();

            PortalAccountView view = fixture.as(school, () ->
                    service.createParentAccount(mother.uuid(), shareLogin(email)));

            assertThat(view.alsoStaff()).isTrue();
            assertThat(linkedAccountOf(mother).getId()).isEqualTo(teacher);
            assertThat(rolesOf(teacher)).containsExactlyInAnyOrder("TEACHER", "PARENT");
            assertThat(user(teacher).getPasswordHash()).isEqualTo(hashBefore);
            assertThat(user(teacher).isMustChangePassword()).isEqualTo(flagBefore);
            assertThat(userRepository.findAllByEmail(email)).hasSize(1);
        }

        @Test
        @DisplayName("one login cannot be two guardians'")
        void oneLoginOneGuardian() {
            Long teacher = fixture.teacher(school, "Sana");
            String email = fixture.emailOf(school, teacher);
            fixture.as(school, () -> service.createParentAccount(mother.uuid(), shareLogin(email)));

            StudentRef other = fixture.enrolled(school, "Other", school.sectionA());
            GuardianRef otherGuardian = fixture.guardianOf(school, other, "Other");

            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.createParentAccount(otherGuardian.uuid(), shareLogin(email))))
                    .isInstanceOf(DuplicateResourceException.class);
            assertThat(linkedAccountOrNull(otherGuardian)).isNull();
        }

        @Test
        @DisplayName("a student's login can never become a parent's")
        void studentLoginRefused() {
            String studentEmail = email("pupil");
            fixture.as(school, () -> service.createStudentAccount(child.uuid(),
                    new CreateStudentAccountRequest(studentEmail, PASSWORD)));

            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.createParentAccount(mother.uuid(), shareLogin(studentEmail))))
                    .isInstanceOf(BusinessRuleException.class);
            assertThat(rolesOf(linkedAccountOf(child).getId())).containsExactly("STUDENT");
        }

        @Test
        @DisplayName("only a staff login can be shared, and only an active one that exists here")
        void onlyActiveStaffLogins() {
            // A PARENT login nobody links: not staff, so not shareable.
            Long portalOnly = fixture.accountWithRoles(school, systemRole("PARENT"));
            assertThatThrownBy(() -> fixture.as(school, () -> service.createParentAccount(
                    mother.uuid(), shareLogin(fixture.emailOf(school, portalOnly)))))
                    .isInstanceOf(BusinessRuleException.class);

            Long suspended = fixture.teacher(school, "Gone");
            fixture.setUserStatus(school, suspended, "SUSPENDED");
            assertThatThrownBy(() -> fixture.as(school, () -> service.createParentAccount(
                    mother.uuid(), shareLogin(fixture.emailOf(school, suspended)))))
                    .isInstanceOf(BusinessRuleException.class);

            assertThatThrownBy(() -> fixture.as(school, () -> service.createParentAccount(
                    mother.uuid(), shareLogin(email("nobody")))))
                    .isInstanceOf(BusinessRuleException.class);

            assertThat(linkedAccountOrNull(mother)).isNull();
        }
    }

    // =====================================================================
    // Student accounts
    // =====================================================================

    @Nested
    @DisplayName("student accounts")
    class StudentAccounts {

        @Test
        @DisplayName("a current student's login is linked, holds only STUDENT, and must change its password")
        void createsStudentLogin() {
            String email = email("ayesha");
            PortalAccountView view = fixture.as(school, () -> service.createStudentAccount(
                    child.uuid(), new CreateStudentAccountRequest(email, PASSWORD)));

            assertThat(view.mustChangePassword()).isTrue();
            User account = linkedAccountOf(child);
            assertThat(account.getEmail()).isEqualTo(email);
            assertThat(account.roleCodes()).containsExactly("STUDENT");
            assertThat(account.getSchoolId()).isEqualTo(school.id());
            assertThat(account.isMustChangePassword()).isTrue();
        }

        @Test
        @DisplayName("a student who already has a login cannot be given another")
        void studentAlreadyLinked() {
            fixture.as(school, () -> service.createStudentAccount(child.uuid(),
                    new CreateStudentAccountRequest(email("first"), PASSWORD)));
            String second = email("second");

            assertThatThrownBy(() -> fixture.as(school, () -> service.createStudentAccount(child.uuid(),
                    new CreateStudentAccountRequest(second, PASSWORD))))
                    .isInstanceOf(DuplicateResourceException.class);
            assertThat(accountExists(second)).isFalse();
        }

        @Test
        @DisplayName("an email already used in the school is refused")
        void duplicateEmail() {
            String taken = fixture.emailOf(school, fixture.teacher(school, "Sana"));

            assertThatThrownBy(() -> fixture.as(school, () -> service.createStudentAccount(child.uuid(),
                    new CreateStudentAccountRequest(taken, PASSWORD))))
                    .isInstanceOf(DuplicateResourceException.class);
            assertThat(linkedAccountOrNull(child)).isNull();
        }

        @Test
        @DisplayName("a student who has left cannot be given a login; an archived one is not found")
        void onlyCurrentStudents() {
            fixture.as(school, () -> studentService.changeStatus(child.uuid(),
                    new UpdateStudentStatusRequest(StudentStatus.GRADUATED, null)));
            assertThatThrownBy(() -> fixture.as(school, () -> service.createStudentAccount(child.uuid(),
                    new CreateStudentAccountRequest(email("left"), PASSWORD))))
                    .isInstanceOf(BusinessRuleException.class);

            StudentRef archived = fixture.admitted(school, "Archived");
            fixture.archiveStudent(school, archived);
            assertThatThrownBy(() -> fixture.as(school, () -> service.createStudentAccount(archived.uuid(),
                    new CreateStudentAccountRequest(email("archived"), PASSWORD))))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // =====================================================================
    // Per-child access
    // =====================================================================

    @Nested
    @DisplayName("per-child portal access")
    class Access {

        @Test
        @DisplayName("switching access on and off takes effect immediately, child by child")
        void togglesPerChild() {
            StudentRef sibling = fixture.enrolled(school, "Bilal", school.sectionB());
            fixture.alsoGuardianOf(school, mother, sibling);
            fixture.as(school, () -> service.createParentAccount(mother.uuid(), newLogin(email("mother"))));
            Long parent = linkedAccountOf(mother).getId();

            PortalAccountsResponse on = fixture.as(school, () ->
                    service.setPortalAccess(child.uuid(), mother.uuid(), true));
            assertThat(on.guardians()).singleElement()
                    .satisfies(g -> assertThat(g.portalAccess()).isTrue());
            assertThat(guardiansOf(child)).containsExactly(parent);
            assertThat(guardiansOf(sibling)).as("the sibling is a separate decision").isEmpty();

            fixture.as(school, () -> service.setPortalAccess(child.uuid(), mother.uuid(), false));
            assertThat(portalAccess(mother.linkId())).isFalse();
            assertThat(guardiansOf(child)).isEmpty();
        }

        @Test
        @DisplayName("a guardian not linked to the child is not found")
        void unlinkedPair() {
            StudentRef stranger = fixture.enrolled(school, "Stranger", school.sectionA());

            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.setPortalAccess(stranger.uuid(), mother.uuid(), true)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("the status view shows each guardian's login and access for this child")
        void statusView() {
            fixture.as(school, () -> service.createParentAccount(mother.uuid(), newLogin(email("mother"))));
            fixture.guardianOf(school, child, "Father");

            PortalAccountsResponse view = fixture.as(school, () -> service.forStudent(child.uuid()));

            assertThat(view.studentId()).isEqualTo(child.uuid());
            assertThat(view.account()).isNull();
            assertThat(view.guardians()).hasSize(2);
            assertThat(view.guardians()).filteredOn(g -> g.account() != null).singleElement()
                    .satisfies(g -> {
                        assertThat(g.guardianId()).isEqualTo(mother.uuid());
                        assertThat(g.portalAccess()).isFalse();
                        assertThat(g.account().enabled()).isTrue();
                    });
        }
    }

    // =====================================================================
    // Revocation
    // =====================================================================

    @Nested
    @DisplayName("revocation")
    class Revocation {

        @Test
        @DisplayName("a portal-only login is suspended, its sessions revoked, and its history kept")
        void revokesPortalLogin() {
            fixture.as(school, () -> service.createParentAccount(mother.uuid(), newLogin(email("mother"))));
            fixture.as(school, () -> service.setPortalAccess(child.uuid(), mother.uuid(), true));
            Long parent = linkedAccountOf(mother).getId();
            Long session = openSession(parent);

            PortalAccountView view = fixture.as(school, () -> service.revokeGuardian(mother.uuid()));

            assertThat(view.enabled()).isFalse();
            assertThat(user(parent).getStatus()).isEqualTo(UserStatus.SUSPENDED);
            assertThat(sessionRevoked(session)).isTrue();
            assertThat(linkedAccountOf(mother).getId()).as("the row and link survive").isEqualTo(parent);
            assertThat(guardiansOf(child)).as("a revoked login is told nothing").isEmpty();
        }

        @Test
        @DisplayName("a teacher-parent loses only PARENT and keeps working as staff")
        void revokesOnlyTheParentRole() {
            Long teacher = fixture.teacher(school, "Sana");
            fixture.as(school, () -> service.createParentAccount(mother.uuid(),
                    shareLogin(fixture.emailOf(school, teacher))));
            Long session = openSession(teacher);

            PortalAccountView view = fixture.as(school, () -> service.revokeGuardian(mother.uuid()));

            assertThat(view.enabled()).isFalse();
            assertThat(view.alsoStaff()).isTrue();
            assertThat(user(teacher).getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(rolesOf(teacher)).containsExactly("TEACHER");
            assertThat(sessionRevoked(session)).isTrue();
        }

        @Test
        @DisplayName("reinstating restores exactly what revoking took")
        void reinstates() {
            fixture.as(school, () -> service.createParentAccount(mother.uuid(), newLogin(email("mother"))));
            Long parent = linkedAccountOf(mother).getId();
            fixture.as(school, () -> service.revokeGuardian(mother.uuid()));
            fixture.as(school, () -> service.reinstateGuardian(mother.uuid()));
            assertThat(user(parent).getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(rolesOf(parent)).containsExactly("PARENT");

            Long teacher = fixture.teacher(school, "Sana");
            StudentRef other = fixture.enrolled(school, "Other", school.sectionA());
            GuardianRef teacherAsGuardian = fixture.guardianOf(school, other, "Sana");
            fixture.as(school, () -> service.createParentAccount(teacherAsGuardian.uuid(),
                    shareLogin(fixture.emailOf(school, teacher))));
            fixture.as(school, () -> service.revokeGuardian(teacherAsGuardian.uuid()));
            fixture.as(school, () -> service.reinstateGuardian(teacherAsGuardian.uuid()));
            assertThat(rolesOf(teacher)).containsExactlyInAnyOrder("TEACHER", "PARENT");
        }

        @Test
        @DisplayName("a student login is suspended, and comes back only while the student is at the school")
        void studentRevocation() {
            fixture.as(school, () -> service.createStudentAccount(child.uuid(),
                    new CreateStudentAccountRequest(email("pupil"), PASSWORD)));
            Long pupil = linkedAccountOf(child).getId();
            Long session = openSession(pupil);

            fixture.as(school, () -> service.revokeStudent(child.uuid()));
            assertThat(user(pupil).getStatus()).isEqualTo(UserStatus.SUSPENDED);
            assertThat(sessionRevoked(session)).isTrue();

            fixture.as(school, () -> studentService.changeStatus(child.uuid(),
                    new UpdateStudentStatusRequest(StudentStatus.WITHDRAWN, null)));
            assertThatThrownBy(() -> fixture.as(school, () -> service.reinstateStudent(child.uuid())))
                    .isInstanceOf(BusinessRuleException.class);
            assertThat(user(pupil).getStatus()).isEqualTo(UserStatus.SUSPENDED);
        }

        @Test
        @DisplayName("revoking a guardian with no login is not found")
        void nothingToRevoke() {
            assertThatThrownBy(() -> fixture.as(school, () -> service.revokeGuardian(mother.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> fixture.as(school, () -> service.revokeStudent(child.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // =====================================================================
    // Another school
    // =====================================================================

    @Nested
    @DisplayName("another school")
    class CrossTenant {

        @Test
        @DisplayName("nothing in another school can be provisioned, linked, switched on, revoked or even seen")
        void everyActionIsNotFound() {
            SchoolRef other = fixture.school("Elsewhere");
            StudentRef theirChild = fixture.enrolled(other, "Theirs", other.sectionA());
            GuardianRef theirGuardian = fixture.guardianOf(other, theirChild, "Theirs");
            fixture.as(other, () -> service.createParentAccount(theirGuardian.uuid(), newLogin(email("theirs"))));
            Long theirParent = TenantContext.runAs(other.id(), () ->
                    transactionTemplate.execute(s -> guardianRepository.findById(theirGuardian.guardianId())
                            .orElseThrow().getUser().getId()));

            assertThatThrownBy(() -> fixture.as(school, () -> service.forStudent(theirChild.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.createStudentAccount(theirChild.uuid(),
                            new CreateStudentAccountRequest(email("steal"), PASSWORD))))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.setPortalAccess(theirChild.uuid(), theirGuardian.uuid(), true)))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> fixture.as(school, () -> service.revokeGuardian(theirGuardian.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> fixture.as(school, () -> service.reinstateGuardian(theirGuardian.uuid())))
                    .isInstanceOf(ResourceNotFoundException.class);

            boolean theirAccess = Boolean.TRUE.equals(TenantContext.runAs(other.id(), () ->
                    transactionTemplate.execute(s -> linkRepository.findById(theirGuardian.linkId())
                            .orElseThrow().isPortalAccess())));
            assertThat(theirAccess).isFalse();
            assertThat(user(theirParent).getStatus()).isEqualTo(UserStatus.ACTIVE);
        }

        @Test
        @DisplayName("another school's staff login cannot be shared with our guardian")
        void cannotShareAForeignLogin() {
            SchoolRef other = fixture.school("Elsewhere");
            Long theirTeacher = fixture.teacher(other, "Foreign");
            String theirEmail = fixture.emailOf(other, theirTeacher);

            assertThatThrownBy(() -> fixture.as(school, () ->
                    service.createParentAccount(mother.uuid(), shareLogin(theirEmail))))
                    .isInstanceOf(BusinessRuleException.class);

            assertThat(linkedAccountOrNull(mother)).isNull();
            assertThat(rolesOf(theirTeacher)).containsExactly("TEACHER");
        }

        @Test
        @DisplayName("an email used in another school is a separate account in this one")
        void sameEmailElsewhereIsSeparate() {
            SchoolRef other = fixture.school("Elsewhere");
            String theirEmail = fixture.emailOf(other, fixture.teacher(other, "Foreign"));

            fixture.as(school, () -> service.createParentAccount(mother.uuid(), newLogin(theirEmail)));

            User ours = linkedAccountOf(mother);
            assertThat(ours.getSchoolId()).isEqualTo(school.id());
            assertThat(ours.roleCodes()).containsExactly("PARENT");
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private static CreateParentAccountRequest newLogin(String email) {
        return new CreateParentAccountRequest(email, PASSWORD, false);
    }

    private static CreateParentAccountRequest shareLogin(String email) {
        return new CreateParentAccountRequest(email, null, true);
    }

    private User linkedAccountOf(GuardianRef guardian) {
        User account = linkedAccountOrNull(guardian);
        assertThat(account).as("guardian has a login").isNotNull();
        return account;
    }

    private User linkedAccountOrNull(GuardianRef guardian) {
        return TenantContext.runAs(school.id(), () -> transactionTemplate.execute(s -> {
            User account = guardianRepository.findById(guardian.guardianId()).orElseThrow().getUser();
            return account == null ? null : userRepository.findById(account.getId()).orElseThrow();
        }));
    }

    private User linkedAccountOf(StudentRef student) {
        User account = linkedAccountOrNull(student);
        assertThat(account).as("student has a login").isNotNull();
        return account;
    }

    private User linkedAccountOrNull(StudentRef student) {
        return TenantContext.runAs(school.id(), () -> transactionTemplate.execute(s -> {
            User account = studentRepository.findById(student.id()).orElseThrow().getUser();
            return account == null ? null : userRepository.findById(account.getId()).orElseThrow();
        }));
    }

    private User user(Long id) {
        return transactionTemplate.execute(s -> userRepository.findById(id).orElseThrow());
    }

    private Set<String> rolesOf(Long id) {
        return Set.copyOf(user(id).roleCodes());
    }

    private boolean accountExists(String email) {
        return Boolean.TRUE.equals(transactionTemplate.execute(s ->
                userRepository.findByEmailAndSchoolId(email, school.id()).isPresent()));
    }

    private boolean portalAccess(Long linkId) {
        return Boolean.TRUE.equals(TenantContext.runAs(school.id(), () -> transactionTemplate.execute(s ->
                linkRepository.findById(linkId).orElseThrow().isPortalAccess())));
    }

    private List<Long> guardiansOf(StudentRef student) {
        return fixture.as(school, () -> audiences.guardiansOf(List.of(student.id())).userIds());
    }

    private com.schoolmanagement.iam.role.Role systemRole(String code) {
        return transactionTemplate.execute(s -> context.getBean(com.schoolmanagement.iam.role.RoleRepository.class)
                .findSystemRoleByCode(code).orElseThrow());
    }

    /** A live refresh token, standing in for a signed-in device. */
    private Long openSession(Long userId) {
        return transactionTemplate.execute(s -> refreshTokenRepository.save(new RefreshToken(userId,
                UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", ""),
                Instant.now().plusSeconds(3600), "127.0.0.1", "test")).getId());
    }

    private boolean sessionRevoked(Long tokenId) {
        return transactionTemplate.execute(s -> refreshTokenRepository.findById(tokenId).orElseThrow().isRevoked());
    }

    private static String email(String local) {
        return local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@accounts.test";
    }
}

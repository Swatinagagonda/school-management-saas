package com.schoolmanagement.communication;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.guardian.Guardian;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.iam.access.AdminAccessService;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Schools, families and portal accounts for the portal notification tests.
 *
 * <p>Shared by {@code AudienceResolverTest} and {@code PortalNotificationTest}
 * so the rules for building a family live in one place. A plain class rather
 * than a Spring bean: it takes what it needs from the application context,
 * so it adds no configuration and the suite keeps sharing one cached context.
 *
 * <h2>Portal accounts are linked with SQL, deliberately</h2>
 *
 * <p>This phase adds no code path that links an account to a guardian or a
 * student -- provisioning is a later phase, and the entity fields are
 * read-only until then. So the fixture links them the way the future
 * provisioning code will leave them: {@code guardians.user_id},
 * {@code students.user_id} and {@code student_guardian.portal_access}, set
 * directly, in the test database, inside the school's own tenant so row-level
 * security still applies. Everything else is built through the real services.
 *
 * <p>Public since P3, whose account tests in {@code portal.account} reuse the
 * same schools and families; those tests create accounts through the real
 * provisioning API instead of the SQL shortcuts here.
 */
public final class PortalFixture {

    /** A school with one class of two sections, signed in as its administrator. */
    public record SchoolRef(Long id, ClassResponse grade, SectionResponse sectionA,
                     SectionResponse sectionB) {
    }

    public record StudentRef(UUID uuid, Long id, String name) {
    }

    public record GuardianRef(Long guardianId, Long linkId, UUID uuid) {
    }

    /** Enrolments are dated here, so a register can be marked on a known school day. */
    public static final LocalDate ENROLLED_ON = LocalDate.of(2026, 4, 1);

    /** Every teacher login's initial password. */
    public static final String TEACHER_PASSWORD = "TeacherPass12345";

    private final PlanRepository plans;
    private final AdminAccessService adminAccess;
    private final SchoolRepository schools;
    private final AcademicSessionRepository sessions;
    private final AcademicStructureService academics;
    private final StudentService studentService;
    private final EnrollmentService enrollments;
    private final StudentRepository studentRepository;
    private final GuardianRepository guardianRepository;
    private final StudentGuardianRepository links;
    private final StaffService staffService;
    private final RoleRepository roles;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final EntityManager entityManager;

    private final Map<Long, UserPrincipal> admins = new HashMap<>();

    public PortalFixture(ApplicationContext context) {
        this.plans = context.getBean(PlanRepository.class);
        this.adminAccess = context.getBean(AdminAccessService.class);
        this.schools = context.getBean(SchoolRepository.class);
        this.sessions = context.getBean(AcademicSessionRepository.class);
        this.academics = context.getBean(AcademicStructureService.class);
        this.studentService = context.getBean(StudentService.class);
        this.enrollments = context.getBean(EnrollmentService.class);
        this.studentRepository = context.getBean(StudentRepository.class);
        this.guardianRepository = context.getBean(GuardianRepository.class);
        this.links = context.getBean(StudentGuardianRepository.class);
        this.staffService = context.getBean(StaffService.class);
        this.roles = context.getBean(RoleRepository.class);
        this.users = context.getBean(UserRepository.class);
        this.passwordEncoder = context.getBean(PasswordEncoder.class);
        this.transactionTemplate = context.getBean(TransactionTemplate.class);
        this.entityManager = context.getBean(EntityManager.class);
    }

    // =====================================================================
    // Schools and context
    // =====================================================================

    public SchoolRef school(String label) {
        var premium = plans.findByCode("PREMIUM").orElseThrow();
        Long schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schools.save(new School(label + " " + u, "PT" + u, "pt" + u, premium)).getId();
        });

        TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status ->
                sessions.save(new AcademicSession("2026-2027",
                        LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true))));

        admins.put(schoolId, principalFor(schoolId, account(schoolId, "admin", "SCHOOL_ADMIN")));
        // As the school's first admin is made when a school registers (2026-11-30): everything switched on.
        Long firstAdmin = admins.get(schoolId).getId();
        TenantContext.runAs(schoolId, () -> adminAccess.grantEverything(firstAdmin));

        SchoolRef partial = new SchoolRef(schoolId, null, null, null);
        ClassResponse grade = as(partial, () -> academics.createClass(
                new ClassRequest("Grade 5", 5, null)));
        SectionResponse a = as(partial, () -> academics.createSection(
                grade.id(), new SectionRequest("A", 40, null)));
        SectionResponse b = as(partial, () -> academics.createSection(
                grade.id(), new SectionRequest("B", 40, null)));

        return new SchoolRef(schoolId, grade, a, b);
    }

    /** Runs as the school: its tenant, a transaction, and its administrator signed in. */
    public <T> T as(SchoolRef school, Supplier<T> action) {
        UserPrincipal admin = admins.get(school.id());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        return TenantContext.runAs(school.id(), () ->
                transactionTemplate.execute(status -> action.get()));
    }

    public void run(SchoolRef school, Runnable action) {
        as(school, () -> {
            action.run();
            return null;
        });
    }

    /**
     * Runs as the school inside a transaction that is then rolled back.
     *
     * <p>For proving AFTER_COMMIT: whatever the action publishes must never be
     * delivered, because the thing it describes never happened.
     */
    public void runRolledBack(SchoolRef school, Runnable action) {
        UserPrincipal admin = admins.get(school.id());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status -> {
            action.run();
            status.setRollbackOnly();
            return null;
        }));
    }

    // =====================================================================
    // Students and families
    // =====================================================================

    public StudentRef enrolled(SchoolRef school, String first, SectionResponse section) {
        StudentRef student = admitted(school, first);
        as(school, () -> enrollments.enrol(
                new EnrollmentRequest(student.uuid(), section.id(), null, ENROLLED_ON)));
        return student;
    }

    public StudentRef admitted(SchoolRef school, String first) {
        StudentDetail detail = as(school, () -> studentService.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));
        Long id = as(school, () -> studentRepository.findByUuid(detail.id()).orElseThrow().getId());
        return new StudentRef(detail.id(), id, detail.fullName());
    }

    /** A guardian linked to one child. Portal access is OFF, as the schema defaults it. */
    public GuardianRef guardianOf(SchoolRef school, StudentRef child, String first) {
        return as(school, () -> {
            Guardian guardian = guardianRepository.save(new Guardian(first, "Parent", "+923001234567"));
            Student student = studentRepository.findByUuid(child.uuid()).orElseThrow();
            Long link = links.save(new StudentGuardian(student, guardian, Relationship.MOTHER)).getId();
            return new GuardianRef(guardian.getId(), link, guardian.getUuid());
        });
    }

    /** Links an existing guardian to another child -- a sibling. Returns the link id. */
    public Long alsoGuardianOf(SchoolRef school, GuardianRef guardian, StudentRef child) {
        return as(school, () -> {
            Guardian g = guardianRepository.findById(guardian.guardianId()).orElseThrow();
            Student student = studentRepository.findByUuid(child.uuid()).orElseThrow();
            return links.save(new StudentGuardian(student, g, Relationship.FATHER)).getId();
        });
    }

    // =====================================================================
    // Portal accounts (see the class note on why this is SQL)
    // =====================================================================

    /** A PARENT login linked from the guardian row. Grants no access on its own. */
    public Long parentAccount(SchoolRef school, GuardianRef guardian) {
        Long userId = account(school.id(), "parent", "PARENT");
        sql(school, "UPDATE guardians SET user_id = :user WHERE id = :id",
                userId, guardian.guardianId());
        return userId;
    }

    /** Links a guardian row to an account that already exists -- the teacher-parent. */
    public void linkGuardianToAccount(SchoolRef school, GuardianRef guardian, Long userId) {
        sql(school, "UPDATE guardians SET user_id = :user WHERE id = :id", userId, guardian.guardianId());
    }

    /** A STUDENT login linked from the student row. */
    public Long studentAccount(SchoolRef school, StudentRef student) {
        Long userId = account(school.id(), "student", "STUDENT");
        sql(school, "UPDATE students SET user_id = :user WHERE id = :id", userId, student.id());
        return userId;
    }

    public void grantPortalAccess(SchoolRef school, Long linkId) {
        sql1(school, "UPDATE student_guardian SET portal_access = TRUE WHERE id = :id", linkId);
    }

    /** Adds a system role to an existing account. */
    public void addSystemRole(SchoolRef school, Long userId, String roleCode) {
        TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status -> {
            User user = users.findById(userId).orElseThrow();
            user.addRole(roles.findSystemRoleByCode(roleCode).orElseThrow());
            return users.save(user);
        }));
    }

    /** An account in this school holding the given roles and nothing else. */
    public Long accountWithRoles(SchoolRef school, Role... granted) {
        return TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status -> {
            User user = new User(school.id(), email("custom"),
                    passwordEncoder.encode("IrrelevantPass12345"), "Custom", "Role");
            for (Role role : granted) {
                user.addRole(role);
            }
            return users.save(user).getId();
        }));
    }

    /** A role belonging to one school, not a system role. */
    public Role schoolRole(SchoolRef school, String code) {
        return transactionTemplate.execute(status -> roles.save(
                new Role(school.id(), code, code + " (school-made)", "Created by the school", false)));
    }

    /** A teacher with a staff record and a TEACHER login. Returns the user id. */
    public Long teacher(SchoolRef school, String first) {
        String email = email(first.toLowerCase());
        as(school, () -> staffService.hire(new StaffRequest(
                first, "Teacher", Gender.FEMALE, "+923001234567", "Teacher",
                StaffType.TEACHING, LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20),
                null, null, null, null, "Mathematics", "MSc", 8,
                new BigDecimal("75000.00"),
                new CreateLoginRequest(email, TEACHER_PASSWORD, "TEACHER"))));
        return as(school, () -> users.findByEmailAndSchoolId(email, school.id()).orElseThrow().getId());
    }

    public SubjectResponse subjectInCurriculum(SchoolRef school, String name, String code) {
        SubjectResponse subject = as(school, () -> academics.createSubject(
                new SubjectRequest(name, code, SubjectType.CORE)));
        as(school, () -> academics.addSubjectToClass(school.grade().id(),
                new ClassSubjectRequest(subject.id(), 100, 40, false)));
        return subject;
    }

    // =====================================================================
    // State changes for the exclusion tests
    // =====================================================================

    public void setUserStatus(SchoolRef school, Long userId, String status) {
        // users is not tenant-aware, so the school is named explicitly.
        TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status1 ->
                entityManager.createNativeQuery(
                                "UPDATE users SET status = :status WHERE id = :id AND school_id = :school")
                        .setParameter("status", status)
                        .setParameter("id", userId)
                        .setParameter("school", school.id())
                        .executeUpdate()));
    }

    public void setStudentStatus(SchoolRef school, StudentRef student, String status) {
        sql2(school, "UPDATE students SET status = :value WHERE id = :id", status, student.id());
    }

    public void archiveStudent(SchoolRef school, StudentRef student) {
        sql1(school, "UPDATE students SET deleted_at = NOW() WHERE id = :id", student.id());
    }

    public void archiveGuardian(SchoolRef school, GuardianRef guardian) {
        sql1(school, "UPDATE guardians SET deleted_at = NOW() WHERE id = :id", guardian.guardianId());
    }

    // =====================================================================
    // Reading what was sent
    // =====================================================================

    /** Who received a notification of this type, in this school. */
    @SuppressWarnings("unchecked")
    public List<Long> recipients(SchoolRef school, NotificationType type) {
        return TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status ->
                ((List<Number>) entityManager.createNativeQuery(
                                "SELECT user_id FROM notifications WHERE type = :type ORDER BY user_id")
                        .setParameter("type", type.name())
                        .getResultList())
                        .stream().map(Number::longValue).toList()));
    }

    /** The link one recipient's notification of this type opens. */
    public String linkFor(SchoolRef school, Long userId, NotificationType type) {
        return TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status ->
                (String) entityManager.createNativeQuery(
                                "SELECT link FROM notifications WHERE user_id = :user AND type = :type")
                        .setParameter("user", userId)
                        .setParameter("type", type.name())
                        .getSingleResult()));
    }

    /** The user id of the school's administrator. */
    public Long adminId(SchoolRef school) {
        return admins.get(school.id()).getId();
    }

    /** An account's sign-in email. */
    public String emailOf(SchoolRef school, Long userId) {
        return TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status ->
                users.findById(userId).orElseThrow().getEmail()));
    }

    // =====================================================================
    // Internals
    // =====================================================================

    private Long account(Long schoolId, String local, String roleCode) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            Role role = roles.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId, email(local),
                    passwordEncoder.encode("IrrelevantPass12345"), "Test", roleCode);
            user.addRole(role);
            return users.save(user).getId();
        }));
    }

    private UserPrincipal principalFor(Long schoolId, Long userId) {
        User loaded = TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status ->
                users.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        return UserPrincipal.from(loaded);
    }

    private static String email(String local) {
        return local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@portal.test";
    }

    private void sql(SchoolRef school, String statement, Long user, Long id) {
        TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status ->
                entityManager.createNativeQuery(statement)
                        .setParameter("user", user)
                        .setParameter("id", id)
                        .executeUpdate()));
    }

    private void sql1(SchoolRef school, String statement, Long id) {
        TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status ->
                entityManager.createNativeQuery(statement)
                        .setParameter("id", id)
                        .executeUpdate()));
    }

    private void sql2(SchoolRef school, String statement, String value, Long id) {
        TenantContext.runAs(school.id(), () -> transactionTemplate.execute(status ->
                entityManager.createNativeQuery(statement)
                        .setParameter("value", value)
                        .setParameter("id", id)
                        .executeUpdate()));
    }
}

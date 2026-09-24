package com.schoolmanagement.portal;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.communication.NoticeAudience;
import com.schoolmanagement.communication.NoticeService;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.communication.dto.NoticeRequest;
import com.schoolmanagement.communication.dto.NoticeResponse;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.GradingService;
import com.schoolmanagement.exams.MarksService;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.GradeBandRequest;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.finance.FeeFrequency;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.FeeSetupService;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.iam.auth.AuthService;
import com.schoolmanagement.iam.auth.dto.ChangePasswordRequest;
import com.schoolmanagement.iam.permission.PermissionRepository;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import com.schoolmanagement.portal.account.PortalAccountService;
import com.schoolmanagement.portal.account.dto.CreateParentAccountRequest;
import com.schoolmanagement.portal.account.dto.CreateStudentAccountRequest;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Two schools of families, built once, for the portal read tests.
 *
 * <p>Every account is issued through {@link PortalAccountService} and every
 * temporary password replaced through {@link AuthService}, exactly as a real
 * family's would be. The one exception is {@link #feelessParent}, whose
 * school-made role is how a test proves the fees gate on its own.
 *
 * <p>School A, Grade 5, current session:
 * <ul>
 *   <li><b>mother</b> -- Ayesha (A, access ON), Bilal (B, access OFF),
 *       Ella (A, access ON, GRADUATED), Dania (A, access ON, ARCHIVED)</li>
 *   <li><b>father</b> -- Cyrus (A, access ON): another family</li>
 *   <li><b>ayeshaAccount</b> -- Ayesha's own student login</li>
 *   <li><b>revokedParent</b> -- Cyrus's grandmother, access ON, login revoked</li>
 *   <li><b>feelessParent</b> -- Cyrus's aunt, access ON, a role with
 *       {@code portal:parent} but not {@code portal:fees}</li>
 * </ul>
 * School B: Zara and her mother, access ON.
 *
 * <p>Exams: {@code midterm} published (Ayesha 72, Cyrus 55), {@code finals}
 * not published (Ayesha 90). Fees: April invoices for Grade 5; one payment
 * for Ayesha carrying an office note. Notices: one per audience, plus a
 * Grade 6 class notice, a Section B notice, a draft, and school B's own.
 */
public final class PortalWorld {

    public static final String PASSWORD = "PortalReady12345";
    public static final String OFFICE_NOTE = "Office only: paid after a reminder call";
    private static final String START = "PortalStart12345";
    private static final LocalDate SCHOOL_DAY = LocalDate.of(2026, 4, 6);

    public final PortalFixture fixture;
    public final SchoolRef school;
    public final SchoolRef other;
    public ClassResponse grade6;

    public StudentRef ayesha;
    public StudentRef bilal;
    public StudentRef ella;
    public StudentRef dania;
    public StudentRef cyrus;
    public StudentRef zara;

    public GuardianRef mother;
    public GuardianRef father;
    public GuardianRef zaraMother;

    public Long motherUser;
    public Long fatherUser;
    public Long ayeshaUser;
    public Long zaraMotherUser;
    public Long revokedParentUser;
    public Long feelessParentUser;
    public Long teacherUser;

    public UUID midterm;
    public UUID finals;

    private final ApplicationContext context;
    private final TransactionTemplate tx;

    public PortalWorld(ApplicationContext context) {
        this.context = context;
        this.tx = context.getBean(TransactionTemplate.class);
        this.fixture = new PortalFixture(context);
        this.school = fixture.school("PortalRead");
        this.other = fixture.school("PortalElsewhere");
        build();
    }

    // =====================================================================
    // Signing in
    // =====================================================================

    /** Runs as this account: its tenant, a transaction, its principal. */
    public <T> T as(SchoolRef in, Long userId, Supplier<T> action) {
        UserPrincipal principal = principal(in, userId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        try {
            return TenantContext.runAs(in.id(), () -> tx.execute(status -> action.get()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /** A real signed access token for this account. */
    public String token(Long userId) {
        User user = tx.execute(s -> context.getBean(UserRepository.class).findById(userId).orElseThrow());
        return context.getBean(JwtService.class)
                .issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    public String adminToken(SchoolRef in) {
        return token(fixture.adminId(in));
    }

    public UserPrincipal principal(SchoolRef in, Long userId) {
        return UserPrincipal.from(TenantContext.runAs(in.id(), () -> tx.execute(s ->
                context.getBean(UserRepository.class).findByIdWithRolesAndPermissions(userId).orElseThrow())));
    }

    // =====================================================================
    // Building
    // =====================================================================

    private void build() {
        AcademicStructureService academics = context.getBean(AcademicStructureService.class);
        StudentService students = context.getBean(StudentService.class);

        ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
        bilal = fixture.enrolled(school, "Bilal", school.sectionB());
        ella = fixture.enrolled(school, "Ella", school.sectionA());
        dania = fixture.enrolled(school, "Dania", school.sectionA());
        cyrus = fixture.enrolled(school, "Cyrus", school.sectionA());
        zara = fixture.enrolled(other, "Zara", other.sectionA());
        grade6 = fixture.as(school, () -> academics.createClass(new ClassRequest("Grade 6", 6, null)));

        mother = fixture.guardianOf(school, ayesha, "Mother");
        fixture.alsoGuardianOf(school, mother, bilal);
        fixture.alsoGuardianOf(school, mother, ella);
        fixture.alsoGuardianOf(school, mother, dania);
        father = fixture.guardianOf(school, cyrus, "Father");
        GuardianRef grandmother = fixture.guardianOf(school, cyrus, "Grandmother");
        GuardianRef aunt = fixture.guardianOf(school, cyrus, "Aunt");
        zaraMother = fixture.guardianOf(other, zara, "ZaraMother");

        motherUser = parentLogin(school, mother, ayesha, ella, dania);
        fatherUser = parentLogin(school, father, cyrus);
        revokedParentUser = parentLogin(school, grandmother, cyrus);
        zaraMotherUser = parentLogin(other, zaraMother, zara);
        ayeshaUser = studentLogin(school, ayesha);
        feelessParentUser = feelessParent(aunt);
        teacherUser = fixture.teacher(school, "Sana");
        ready(teacherUser, PortalFixture.TEACHER_PASSWORD);

        fixture.as(school, () -> service().revokeGuardian(grandmother.uuid()));
        fixture.as(school, () -> students.changeStatus(ella.uuid(),
                new UpdateStudentStatusRequest(StudentStatus.GRADUATED, null)));
        fixture.run(school, () -> students.delete(dania.uuid()));

        attendance();
        exams();
        fees();
        notices();
    }

    private Long parentLogin(SchoolRef in, GuardianRef guardian, StudentRef... visible) {
        String email = "parent+" + UUID.randomUUID().toString().substring(0, 8) + "@world.test";
        fixture.as(in, () -> service().createParentAccount(guardian.uuid(),
                new CreateParentAccountRequest(email, START, false)));
        for (StudentRef child : visible) {
            fixture.as(in, () -> service().setPortalAccess(child.uuid(), guardian.uuid(), true));
        }
        Long userId = TenantContext.runAs(in.id(), () -> tx.execute(s ->
                context.getBean(GuardianRepository.class).findById(guardian.guardianId())
                        .orElseThrow().getUser().getId()));
        ready(userId, START);
        return userId;
    }

    private Long studentLogin(SchoolRef in, StudentRef student) {
        String email = "pupil+" + UUID.randomUUID().toString().substring(0, 8) + "@world.test";
        fixture.as(in, () -> service().createStudentAccount(student.uuid(),
                new CreateStudentAccountRequest(email, START)));
        Long userId = TenantContext.runAs(in.id(), () -> tx.execute(s ->
                context.getBean(StudentRepository.class).findById(student.id())
                        .orElseThrow().getUser().getId()));
        ready(userId, START);
        return userId;
    }

    /** A login whose only role grants portal:parent without portal:fees. */
    private Long feelessParent(GuardianRef aunt) {
        Role role = tx.execute(s -> {
            Role made = new Role(school.id(), "PARENT_NO_FEES", "Parent without fees", "Test", false);
            made.setPermissions(new HashSet<>(context.getBean(PermissionRepository.class)
                    .findAllByCodeIn(List.of("portal:parent"))));
            return context.getBean(RoleRepository.class).save(made);
        });
        Long userId = fixture.accountWithRoles(school, role);
        fixture.linkGuardianToAccount(school, aunt, userId);
        fixture.as(school, () -> service().setPortalAccess(cyrus.uuid(), aunt.uuid(), true));
        return userId;
    }

    /** Replaces the temporary password, as the account's owner would on first sign-in. */
    private void ready(Long userId, String current) {
        context.getBean(AuthService.class).changePassword(userId, new ChangePasswordRequest(current, PASSWORD));
    }

    private void attendance() {
        fixture.as(school, () -> context.getBean(AttendanceCalendarService.class).updateSettings(
                new AttendanceSettingsRequest(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY),
                        new BigDecimal("75.00"), false, false)));
        fixture.as(school, () -> context.getBean(AttendanceService.class).mark(new MarkAttendanceRequest(
                school.sectionA().id(), SCHOOL_DAY,
                List.of(new StudentAttendanceEntry(ayesha.uuid(), AttendanceStatus.ABSENT, null),
                        new StudentAttendanceEntry(cyrus.uuid(), AttendanceStatus.PRESENT, null)),
                false)));
    }

    private void exams() {
        ExamService examService = context.getBean(ExamService.class);
        MarksService marks = context.getBean(MarksService.class);
        SubjectResponse maths = fixture.subjectInCurriculum(school, "Mathematics", "MATH");
        fixture.as(school, () -> context.getBean(GradingService.class).create(new GradeBandRequest(
                "P", new BigDecimal("0.00"), new BigDecimal("100.00"), null, null, true)));

        ExamResponse mid = fixture.as(school, () -> examService.create(new ExamRequest(
                "Midterm", ExamType.MIDTERM, new BigDecimal("100.00"),
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10))));
        ExamScheduleResponse midPaper = fixture.as(school, () -> examService.addSchedule(mid.id(),
                new ExamScheduleRequest(school.grade().id(), maths.id(), LocalDate.of(2026, 9, 1),
                        null, null, new BigDecimal("100.00"), new BigDecimal("40.00"), null)));
        fixture.as(school, () -> marks.save(new SaveMarksRequest(midPaper.id(), List.of(
                new MarkEntry(ayesha.uuid(), new BigDecimal("72"), false, null),
                new MarkEntry(cyrus.uuid(), new BigDecimal("55"), false, null))), school.sectionA().id()));
        fixture.as(school, () -> examService.publish(mid.id()));
        midterm = mid.id();

        ExamResponse fin = fixture.as(school, () -> examService.create(new ExamRequest(
                "Finals", ExamType.FINAL, new BigDecimal("100.00"),
                LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 10))));
        ExamScheduleResponse finPaper = fixture.as(school, () -> examService.addSchedule(fin.id(),
                new ExamScheduleRequest(school.grade().id(), maths.id(), LocalDate.of(2027, 2, 1),
                        null, null, new BigDecimal("100.00"), new BigDecimal("40.00"), null)));
        fixture.as(school, () -> marks.save(new SaveMarksRequest(finPaper.id(), List.of(
                new MarkEntry(ayesha.uuid(), new BigDecimal("90"), false, null))), school.sectionA().id()));
        finals = fin.id();
    }

    private void fees() {
        FeeSetupService setup = context.getBean(FeeSetupService.class);
        FeeHeadResponse tuition = fixture.as(school, () -> setup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("5000.00"), false, 0)));
        fixture.as(school, () -> setup.createStructure(new FeeStructureRequest("Grade 5 fees",
                school.grade().id(), null, List.of(new FeeStructureItemRequest(tuition.id(),
                new BigDecimal("5000.00"), FeeFrequency.MONTHLY, 10)))));
        fixture.as(school, () -> context.getBean(InvoiceService.class).generate(
                new GenerateInvoicesRequest("2026-04", LocalDate.of(2026, 4, 1), null, null)));
        fixture.as(school, () -> context.getBean(PaymentService.class).record(new RecordPaymentRequest(
                ayesha.uuid(), new BigDecimal("2000.00"), PaymentMethod.CASH, "REF-1", null, OFFICE_NOTE,
                List.of())));
    }

    private void notices() {
        publish(school, "N-ALL", NoticeAudience.ALL, null, null);
        publish(school, "N-PARENTS", NoticeAudience.PARENTS, null, null);
        publish(school, "N-STUDENTS", NoticeAudience.STUDENTS, null, null);
        publish(school, "N-STAFF", NoticeAudience.STAFF, null, null);
        publish(school, "N-TEACHERS", NoticeAudience.TEACHERS, null, null);
        publish(school, "N-GRADE5", NoticeAudience.CLASS, school.grade().id(), null);
        publish(school, "N-GRADE6", NoticeAudience.CLASS, grade6.id(), null);
        publish(school, "N-SECTION-A", NoticeAudience.SECTION, null, school.sectionA().id());
        publish(school, "N-SECTION-B", NoticeAudience.SECTION, null, school.sectionB().id());
        publish(other, "N-OTHER-SCHOOL", NoticeAudience.ALL, null, null);
        // A draft, never published.
        fixture.as(school, () -> context.getBean(NoticeService.class).create(new NoticeRequest(
                "N-DRAFT", "Not yet", NoticeAudience.ALL, null, null, null, null, false)));
    }

    private void publish(SchoolRef in, String title, NoticeAudience audience, UUID classId, UUID sectionId) {
        NoticeService notices = context.getBean(NoticeService.class);
        NoticeResponse notice = fixture.as(in, () -> notices.create(new NoticeRequest(
                title, "Body of " + title, audience, classId, sectionId, null, null, false)));
        fixture.as(in, () -> notices.publish(notice.id()));
    }

    private PortalAccountService service() {
        return context.getBean(PortalAccountService.class);
    }
}

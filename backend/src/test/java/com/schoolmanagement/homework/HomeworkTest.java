package com.schoolmanagement.homework;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkLists;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkRequest;
import com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse;
import com.schoolmanagement.homework.dto.HomeworkDtos.PostOption;
import com.schoolmanagement.homework.dto.HomeworkDtos.SectionRef;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.assignment.TeacherAssignmentService;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.portal.PortalService;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Homework, step one (owner, 2026-11-06): a teacher posts for their own section and subject only, to several
 * sections at once, with up to three PDFs or photos whose type is read from the file itself. The poster edits
 * and deletes; the admin and principal have no homework at all; the class teacher sees their class's; families
 * see their own child's section only.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Homework")
class HomeworkTest {

    private static final byte[] PNG = withHeader(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
    private static final byte[] PDF = withHeader("%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII));

    @Autowired private ApplicationContext context;
    @Autowired private HomeworkService homework;
    @Autowired private HomeworkAlertService homeworkAlerts;
    @Autowired private PortalService portal;
    @Autowired private TeacherAssignmentService assignments;
    @Autowired private AcademicStructureService academics;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private StaffRepository staffRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private TransactionTemplate tx;
    @Autowired private EntityManager entityManager;

    private PortalFixture fixture;
    private SchoolRef school;
    private SubjectResponse maths;
    private SubjectResponse science;
    private Long sana;
    private Long tara;
    private StudentRef inA;
    private StudentRef inB;
    private Long parentOfA;
    private LocalDate due;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Homework");
        maths = fixture.subjectInCurriculum(school, "Mathematics", "MATH");
        science = fixture.subjectInCurriculum(school, "Science", "SCI");
        sana = fixture.teacher(school, "Sana");
        tara = fixture.teacher(school, "Tara");
        fixture.as(school, () -> assignments.assign(new TeacherAssignmentRequest(staffOf(sana), school.sectionA().id(), maths.id())));
        fixture.as(school, () -> assignments.assign(new TeacherAssignmentRequest(staffOf(sana), school.sectionB().id(), maths.id())));
        fixture.as(school, () -> assignments.assign(new TeacherAssignmentRequest(staffOf(tara), school.sectionA().id(), science.id())));

        inA = fixture.enrolled(school, "Asha", school.sectionA());
        inB = fixture.enrolled(school, "Bina", school.sectionB());
        GuardianRef mother = fixture.guardianOf(school, inA, "Mother");
        parentOfA = fixture.parentAccount(school, mother);
        fixture.grantPortalAccess(school, mother.linkId());
        due = LocalDate.now().plusDays(7);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("a teacher is offered only their own sections and subjects")
    void options() {
        List<PostOption> offered = as(sana, () -> homework.options());
        assertThat(offered).extracting(PostOption::subjectName).containsOnly("Mathematics");
        assertThat(offered).extracting(PostOption::sectionId)
                .containsExactlyInAnyOrder(school.sectionA().id(), school.sectionB().id());
    }

    @Test
    @DisplayName("one homework can go to several sections at once")
    void severalSections() {
        HomeworkResponse posted = as(sana, () -> homework.post(request(maths, school.sectionA().id(), school.sectionB().id())));

        assertThat(posted.sections()).extracting(SectionRef::id)
                .containsExactlyInAnyOrder(school.sectionA().id(), school.sectionB().id());
        assertThat(posted.mine()).isTrue();
    }

    @Test
    @DisplayName("a teacher cannot post for a subject or section they do not teach")
    void onlyOwnAssignments() {
        assertThatThrownBy(() -> as(tara, () -> homework.post(request(maths, school.sectionA().id()))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(tara, () -> homework.post(request(science, school.sectionB().id()))))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("the due day cannot be in the past")
    void noPastDueDay() {
        assertThatThrownBy(() -> as(sana, () -> homework.post(new HomeworkRequest(List.of(school.sectionA().id()),
                maths.id(), "Page 12", LocalDate.now().minusDays(3)))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("the next school day skips the days the school does not work")
    void nextSchoolDay() {
        fixture.as(school, () -> calendar.updateSettings(new AttendanceSettingsRequest(
                EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), new BigDecimal("75.00"), false, false)));

        LocalDate friday = LocalDate.of(2026, 11, 6);
        assertThat(as(sana, () -> homework.nextSchoolDay(friday))).isEqualTo(LocalDate.of(2026, 11, 9));
        assertThat(as(sana, () -> homework.nextSchoolDay(friday.minusDays(1)))).isEqualTo(friday);
    }

    @Test
    @DisplayName("only the poster may edit; the subject stays as posted")
    void onlyPosterEdits() {
        HomeworkResponse posted = as(sana, () -> homework.post(request(maths, school.sectionA().id())));

        HomeworkResponse changed = as(sana, () -> homework.update(posted.id(), new HomeworkRequest(
                List.of(school.sectionA().id(), school.sectionB().id()), maths.id(), "Pages 12 and 13", due.plusDays(1))));
        assertThat(changed.body()).isEqualTo("Pages 12 and 13");
        assertThat(changed.sections()).hasSize(2);

        assertThatThrownBy(() -> as(tara, () -> homework.update(posted.id(), request(maths, school.sectionA().id()))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> fixture.as(school, () -> homework.update(posted.id(), request(maths, school.sectionA().id()))))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(sana, () -> homework.update(posted.id(), request(science, school.sectionA().id()))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("only the poster deletes it: not another teacher, not the admin")
    void deleting() {
        HomeworkResponse posted = as(sana, () -> homework.post(request(maths, school.sectionA().id())));

        assertThatThrownBy(() -> as(tara, () -> {
            homework.delete(posted.id());
            return null;
        })).isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> fixture.run(school, () -> homework.delete(posted.id())))
                .isInstanceOf(AccessDeniedException.class);

        as(sana, () -> {
            homework.delete(posted.id());
            return null;
        });
        assertThat(as(sana, () -> homework.lists()).mine()).isEmpty();
    }

    @Test
    @DisplayName("post again copies the sections and attachments for a new day")
    void postAgain() {
        HomeworkResponse posted = as(sana, () -> homework.post(request(maths, school.sectionA().id(), school.sectionB().id())));
        as(sana, () -> homework.addFile(posted.id(), "sheet.pdf", PDF));

        HomeworkResponse copy = as(sana, () -> homework.repeat(posted.id(), due.plusDays(7)));

        assertThat(copy.id()).isNotEqualTo(posted.id());
        assertThat(copy.dueOn()).isEqualTo(due.plusDays(7));
        assertThat(copy.sections()).hasSize(2);
        assertThat(copy.files()).singleElement().satisfies(f -> assertThat(f.fileName()).isEqualTo("sheet.pdf"));
    }

    @Test
    @DisplayName("the file type is read from the file itself, not its name; at most three files")
    void fileType() {
        HomeworkResponse posted = as(sana, () -> homework.post(request(maths, school.sectionA().id())));

        byte[] html = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> as(sana, () -> homework.addFile(posted.id(), "worksheet.pdf", html)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Only a PDF or a photo");

        HomeworkResponse withPng = as(sana, () -> homework.addFile(posted.id(), "notes.pdf", PNG));
        assertThat(withPng.files()).singleElement()
                .satisfies(f -> assertThat(f.contentType()).isEqualTo("image/png"));

        as(sana, () -> homework.addFile(posted.id(), "b.pdf", PDF));
        as(sana, () -> homework.addFile(posted.id(), "c.pdf", PDF));
        assertThatThrownBy(() -> as(sana, () -> homework.addFile(posted.id(), "d.pdf", PDF)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("at most 3");

        assertThatThrownBy(() -> as(tara, () -> homework.addFile(posted.id(), "e.pdf", PDF)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("the admin and principal hold no homework permission")
    void noHomeworkForOffice() {
        Number held = fixture.as(school, () -> (Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM role_permissions rp JOIN roles r ON r.id = rp.role_id "
                        + "JOIN permissions p ON p.id = rp.permission_id "
                        + "WHERE r.school_id IS NULL AND r.code IN ('SCHOOL_ADMIN', 'PRINCIPAL') AND p.code LIKE 'homework:%'")
                .getSingleResult());
        assertThat(held.intValue()).isZero();
    }

    @Test
    @DisplayName("a file over 5 MB is refused")
    void fileSize() {
        HomeworkResponse posted = as(sana, () -> homework.post(request(maths, school.sectionA().id())));
        byte[] big = Arrays.copyOf(PDF, HomeworkService.MAX_FILE_BYTES + 1);

        assertThatThrownBy(() -> as(sana, () -> homework.addFile(posted.id(), "big.pdf", big)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("5 MB");
    }

    @Test
    @DisplayName("the class teacher sees their class's homework, from any teacher")
    void classTeacherSees() {
        fixture.as(school, () -> academics.updateSection(school.sectionA().id(),
                new SectionRequest(school.sectionA().name(), null, staffOf(tara))));
        as(sana, () -> homework.post(request(maths, school.sectionA().id())));

        HomeworkLists lists = as(tara, () -> homework.lists());
        assertThat(lists.myClass()).singleElement().satisfies(h -> {
            assertThat(h.subjectName()).isEqualTo("Mathematics");
            assertThat(h.mine()).isFalse();
        });
    }

    @Test
    @DisplayName("a parent sees their own child's section only, and cannot open another section's file")
    void portalOwnSectionOnly() {
        HomeworkResponse forA = as(sana, () -> homework.post(request(maths, school.sectionA().id())));
        HomeworkResponse forB = as(sana, () -> homework.post(request(maths, school.sectionB().id())));
        as(sana, () -> homework.addFile(forA.id(), "a.pdf", PDF));
        UUID fileOfB = as(sana, () -> homework.addFile(forB.id(), "b.pdf", PDF)).files().getFirst().id();
        UUID fileOfA = as(sana, () -> homework.lists()).mine().stream()
                .filter(h -> h.id().equals(forA.id())).findFirst().orElseThrow().files().getFirst().id();

        assertThat(as(parentOfA, () -> portal.childHomework(inA.uuid())))
                .extracting(HomeworkResponse::id).containsExactly(forA.id());
        assertThat(as(parentOfA, () -> portal.childHomeworkFile(inA.uuid(), fileOfA)).contentType())
                .isEqualTo("application/pdf");
        assertThatThrownBy(() -> as(parentOfA, () -> portal.childHomeworkFile(inA.uuid(), fileOfB)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> as(parentOfA, () -> portal.childHomework(inB.uuid())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // =====================================================================
    // Step two: the evening message, Send now, and the cards
    // =====================================================================

    @Test
    @DisplayName("the evening message waits for its time, covers the next school day, and is sent once")
    void eveningOnce() {
        LocalDate today = LocalDate.now();
        LocalDate next = as(sana, () -> homework.nextSchoolDay(today));
        as(sana, () -> homework.post(new HomeworkRequest(List.of(school.sectionA().id(), school.sectionB().id()),
                maths.id(), "Page 12", next)));

        assertThat(fixture.as(school, () -> homeworkAlerts.sendEveningIfDue(today, LocalTime.of(17, 0)))).isZero();
        assertThat(fixture.as(school, () -> homeworkAlerts.sendEveningIfDue(today, LocalTime.of(18, 0)))).isEqualTo(2);
        assertThat(fixture.as(school, () -> homeworkAlerts.sendEveningIfDue(today, LocalTime.of(19, 0)))).isZero();
        assertThat(homeworkRows()).isEqualTo(2);
    }

    @Test
    @DisplayName("the next school day skips days off: Friday evening covers Monday, and Saturday does not send again")
    void eveningSkipsDaysOff() {
        fixture.as(school, () -> calendar.updateSettings(new AttendanceSettingsRequest(
                EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), new BigDecimal("75.00"), false, false)));
        LocalDate friday = LocalDate.now().with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.FRIDAY));
        LocalDate monday = friday.plusDays(3);
        as(sana, () -> homework.post(new HomeworkRequest(List.of(school.sectionA().id()), maths.id(), "Page 12", monday)));

        assertThat(fixture.as(school, () -> homeworkAlerts.sendEveningIfDue(friday, LocalTime.of(18, 30)))).isEqualTo(1);
        assertThat(fixture.as(school, () -> homeworkAlerts.sendEveningIfDue(friday.plusDays(1), LocalTime.of(18, 30)))).isZero();
    }

    @Test
    @DisplayName("send now: only the poster, only once, and it is left out of the evening message")
    void sendNow() {
        LocalDate today = LocalDate.now();
        LocalDate next = as(sana, () -> homework.nextSchoolDay(today));
        HomeworkResponse posted = as(sana, () -> homework.post(new HomeworkRequest(
                List.of(school.sectionA().id()), maths.id(), "Bring the project tomorrow", next)));

        assertThatThrownBy(() -> as(tara, () -> homeworkAlerts.sendNow(posted.id())))
                .isInstanceOf(AccessDeniedException.class);
        HomeworkResponse sent = as(sana, () -> homeworkAlerts.sendNow(posted.id()));
        assertThat(sent.sentNowAt()).isNotNull();
        assertThat(homeworkRows()).isEqualTo(1);
        assertThatThrownBy(() -> as(sana, () -> homeworkAlerts.sendNow(posted.id())))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(fixture.as(school, () -> homeworkAlerts.sendEveningIfDue(today, LocalTime.of(18, 0)))).isZero();
        assertThat(homeworkRows()).isEqualTo(1);
    }

    @Test
    @DisplayName("the teacher card counts this week's homework")
    void teacherSummary() {
        as(sana, () -> homework.post(request(maths, school.sectionA().id())));
        as(sana, () -> homework.post(request(maths, school.sectionB().id())));

        assertThat(as(sana, () -> homework.summary()).postedThisWeek()).isEqualTo(2);
        assertThat(as(tara, () -> homework.summary()).postedThisWeek()).isZero();
    }

    @Test
    @DisplayName("the portal card shows homework due on the next school day, for the parent's own child only")
    void dueNext() {
        LocalDate next = as(sana, () -> homework.nextSchoolDay(LocalDate.now()));
        as(sana, () -> homework.post(new HomeworkRequest(List.of(school.sectionA().id()), maths.id(), "Page 12\nand 13", next)));
        as(sana, () -> homework.post(new HomeworkRequest(List.of(school.sectionB().id()), maths.id(), "Other section", next)));
        as(sana, () -> homework.post(new HomeworkRequest(List.of(school.sectionA().id()), maths.id(), "Later", next.plusDays(14))));

        var card = as(parentOfA, () -> portal.homeworkDueNext());
        assertThat(card.dueOn()).isEqualTo(next);
        assertThat(card.children()).singleElement().satisfies(child -> {
            assertThat(child.childId()).isEqualTo(inA.uuid());
            assertThat(child.items()).singleElement().satisfies(item -> assertThat(item.firstLine()).isEqualTo("Page 12"));
        });
    }

    private int homeworkRows() {
        return fixture.as(school, () -> ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM message_outbox WHERE alert = 'HOMEWORK'").getSingleResult()).intValue());
    }

    // =====================================================================

    private HomeworkRequest request(SubjectResponse subject, UUID... sections) {
        return new HomeworkRequest(List.of(sections), subject.id(), "Page 12, questions 1 to 5", due);
    }

    private UUID staffOf(Long userId) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s ->
                staffRepository.findByUserId(userId).orElseThrow().getUuid()));
    }

    private <T> T as(Long userId, Supplier<T> action) {
        UserPrincipal principal = UserPrincipal.from(TenantContext.runAs(school.id(), () -> tx.execute(s ->
                userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow())));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        try {
            return TenantContext.runAs(school.id(), () -> tx.execute(status -> action.get()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static byte[] withHeader(byte[] header) {
        return Arrays.copyOf(header, header.length + 64);
    }
}

package com.schoolmanagement.ai;

import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.TeacherDraft;
import com.schoolmanagement.ai.dto.AiDtos.TeacherDraftRequest;
import com.schoolmanagement.ai.dto.AiDtos.TeacherDraftRequest.Kind;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.ai.provider.SimulatedAiProvider;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.assignment.TeacherAssignmentService;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

/**
 * Teacher drafts (owner, 2026-11-28), on sample answers: only the class, the subject and the topic are sent, for a
 * class and subject the teacher teaches; MCQs come with an answer key; nothing is saved.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AI teacher drafts")
class AiTeacherServiceTest {

    @Autowired private ApplicationContext context;
    @Autowired private AiTeacherService teacher;
    @Autowired private AiService ai;
    @Autowired private AiUsageRepository usage;
    @Autowired private TeacherAssignmentService assignments;
    @Autowired private StaffRepository staffRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private TransactionTemplate tx;
    @MockitoSpyBean private SimulatedAiProvider simulated;

    private PortalFixture fixture;
    private SchoolRef school;
    private SubjectResponse maths;
    private SubjectResponse science;
    private Long sana;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("AI drafts");
        maths = fixture.subjectInCurriculum(school, "Mathematics", "MATH");
        science = fixture.subjectInCurriculum(school, "Science", "SCI");
        sana = fixture.teacher(school, "Sana");
        UUID staffId = TenantContext.runAs(school.id(), () -> tx.execute(s ->
                staffRepository.findByUserId(sana).orElseThrow().getUuid()));
        fixture.as(school, () -> assignments.assign(new TeacherAssignmentRequest(staffId, school.sectionA().id(), maths.id())));
        fixture.as(school, () -> ai.change(new AiSettingsRequest(true, AiSettings.Mode.SIMULATED, false, 300, null, null)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("only the class, the subject and the topic are sent")
    void sendsOnlyClassSubjectTopic() {
        as(sana, () -> teacher.draft(request(Kind.QUESTIONS, maths, "Fractions")));

        ArgumentCaptor<AiRequest> sent = ArgumentCaptor.forClass(AiRequest.class);
        verify(simulated).complete(sent.capture(), any());
        assertThat(sent.getValue().user())
                .isEqualTo("Class: %s. Subject: Mathematics. Topic: Fractions.".formatted(school.grade().name()));
    }

    @Test
    @DisplayName("MCQs come with an answer key, and the use is recorded for the teacher portal")
    void mcqWithAnswerKey() {
        TeacherDraft draft = as(sana, () -> teacher.draft(new TeacherDraftRequest(Kind.MCQ, school.grade().id(),
                maths.id(), "Fractions", 3)));

        assertThat(draft.subjectName()).isEqualTo("Mathematics");
        assertThat(draft.text()).contains("(a)", "(d)", "Answer key", "3. (c)");
        assertThat(TenantContext.runAs(school.id(), () -> usage.findAll())).singleElement().satisfies(row -> {
            assertThat(row.getPortal()).isEqualTo(AiPortal.TEACHER);
            assertThat(row.getFeature()).isEqualTo(AiFeature.MCQ);
        });
    }

    @Test
    @DisplayName("a teacher cannot draft for a subject they do not teach")
    void onlyOwnSubjects() {
        assertThatThrownBy(() -> as(sana, () -> teacher.draft(request(Kind.HOMEWORK, science, "Plants"))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("you teach");
    }

    @Test
    @DisplayName("a phone number typed in the topic is not sent")
    void topicGuarded() {
        assertThatThrownBy(() -> as(sana, () -> teacher.draft(request(Kind.LESSON_PLAN, maths, "call 9845012345"))))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_BLOCKED));
    }

    private TeacherDraftRequest request(Kind kind, SubjectResponse subject, String topic) {
        return new TeacherDraftRequest(kind, school.grade().id(), subject.id(), topic, null);
    }

    private <T> T as(Long userId, Supplier<T> action) {
        UserPrincipal principal = UserPrincipal.from(TenantContext.runAs(school.id(), () -> tx.execute(s ->
                userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow())));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        try {
            return TenantContext.runAs(school.id(), action::get);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}

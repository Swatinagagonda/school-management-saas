package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.StudentHelpRequest;
import com.schoolmanagement.ai.dto.AiDtos.StudentHelpRequest.Kind;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.ai.provider.SimulatedAiProvider;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

/**
 * The student study helper (owner, 2026-11-28), on sample answers: off by default with its own switch, only the
 * typed question is sent, and nothing but a count is kept.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AI student study helper")
class AiStudentServiceTest {

    @Autowired private AiStudentService helper;
    @Autowired private AiService ai;
    @Autowired private AiUsageRepository usage;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private TransactionTemplate tx;
    @MockitoSpyBean private SimulatedAiProvider simulated;

    private Long schoolId;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = tx.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Study " + u, "ST" + u, "st" + u, premium)).getId();
        });
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("off by default, even with the teacher tools on")
    void offByDefault() {
        change(true, false);
        assertThatThrownBy(() -> ask(Kind.EXPLAIN, "What is photosynthesis?"))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_UNAVAILABLE))
                .hasMessageContaining("study helper is switched off");
    }

    @Test
    @DisplayName("switched on: only the typed question is sent, and only a count is kept")
    void onlyTheQuestion() {
        change(false, true);
        String text = ask(Kind.PRACTICE, "  Fractions for class 6  ");

        assertThat(text).contains("Answers");
        ArgumentCaptor<AiRequest> sent = ArgumentCaptor.forClass(AiRequest.class);
        verify(simulated).complete(sent.capture(), any());
        assertThat(sent.getValue().user()).isEqualTo("Fractions for class 6");
        assertThat(TenantContext.runAs(schoolId, () -> usage.findAll())).singleElement().satisfies(row -> {
            assertThat(row.getPortal()).isEqualTo(AiPortal.STUDENT);
            assertThat(row.getFeature()).isEqualTo(AiFeature.PRACTICE);
        });
    }

    @Test
    @DisplayName("a phone number in the question is not sent, and the student is told why")
    void phoneNotSent() {
        change(false, true);
        assertThatThrownBy(() -> ask(Kind.EXPLAIN, "my number is 9845012345"))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_BLOCKED))
                .hasMessageContaining("Never share these here");
    }

    @Test
    @DisplayName("after twenty answers in a day the student is told to try again tomorrow")
    void dailyLimit() {
        change(false, true);
        for (int i = 0; i < StudyHelperDailyLimit.PER_DAY; i++) {
            ask(Kind.EXPLAIN, "Question " + i);
        }
        assertThatThrownBy(() -> ask(Kind.EXPLAIN, "One more"))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_UNAVAILABLE))
                .hasMessage("You have asked 20 questions today. Try again tomorrow.");
    }

    private void change(boolean staff, boolean student) {
        TenantContext.runAs(schoolId, () -> tx.execute(s ->
                ai.change(new AiSettingsRequest(staff, AiSettings.Mode.SIMULATED, student, 300, null, null))));
    }

    private String ask(Kind kind, String question) {
        return TenantContext.runAs(schoolId, () -> helper.help(new StudentHelpRequest(kind, question)).text());
    }
}

package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalAnswer;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalAnswer.Fact;
import com.schoolmanagement.ai.dto.AiDtos.PrincipalQuestion;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.ai.provider.SimulatedAiProvider;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

/**
 * The principal's summary and fixed questions (owner, 2026-11-28), on sample answers: the server computes the
 * numbers, the AI only phrases them, and no name is sent.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AI principal summary")
class AiPrincipalServiceTest {

    @Autowired private ApplicationContext context;
    @Autowired private AiPrincipalService principal;
    @Autowired private AiService ai;
    @Autowired private AiUsageRepository usage;
    @MockitoSpyBean private SimulatedAiProvider simulated;

    private PortalFixture fixture;
    private SchoolRef school;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("AI principal");
        fixture.enrolled(school, "Asha", school.sectionA());
        fixture.enrolled(school, "Bina", school.sectionB());
        fixture.teacher(school, "Sana");
        fixture.as(school, () -> ai.change(new AiSettingsRequest(true, AiSettings.Mode.SIMULATED, false, 300, null, null)));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("a fixed question gets the server's numbers, and the AI is sent those numbers only")
    void fixedQuestion() {
        PrincipalAnswer answer = TenantContext.runAs(school.id(), () -> principal.ask(PrincipalQuestion.NOT_MARKED));

        assertThat(answer.facts()).extracting(Fact::label, Fact::value).contains(
                org.assertj.core.groups.Tuple.tuple("Sections with no attendance marked yet", "2"));
        ArgumentCaptor<AiRequest> sent = ArgumentCaptor.forClass(AiRequest.class);
        verify(simulated).complete(sent.capture(), any());
        assertThat(sent.getValue().user())
                .startsWith("Question: Which sections have not marked attendance yet?")
                .contains("Sections with no attendance marked yet: 2")
                .doesNotContain("Asha", "Bina", "Sana");
        assertThat(answer.text()).contains("Sections with no attendance marked yet 2");
    }

    @Test
    @DisplayName("the daily summary sends no names, and is recorded for the principal portal")
    void summary() {
        PrincipalAnswer answer = TenantContext.runAs(school.id(), () -> principal.summary());

        assertThat(answer.facts()).extracting(Fact::label)
                .contains("Students on roll", "Staff in school today", "Fees collected today", "Fees still owed");
        ArgumentCaptor<AiRequest> sent = ArgumentCaptor.forClass(AiRequest.class);
        verify(simulated).complete(sent.capture(), any());
        assertThat(sent.getValue().user()).contains("Students on roll: 2").doesNotContain("Asha", "Bina", "Sana");
        assertThat(TenantContext.runAs(school.id(), () -> usage.findAll())).singleElement().satisfies(row -> {
            assertThat(row.getPortal()).isEqualTo(AiPortal.PRINCIPAL);
            assertThat(row.getFeature()).isEqualTo(AiFeature.DAILY_SUMMARY);
        });
    }
}

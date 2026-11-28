package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.PortalUse;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The AI foundation (owner, 2026-11-28), always on sample answers: nothing here reaches a real AI service.
 * Off by default, its own switch for the student helper, a monthly limit, nothing personal sent, the school's key
 * stored encrypted and never shown again, and a usage record with no user and no text.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AI foundation")
class AiServiceTest {

    private static final AiRequest TEACHER = new AiRequest("Write five questions.",
            "Class 7, Science, Photosynthesis", 400, "1. What do plants need for photosynthesis?");
    private static final AiRequest STUDENT = new AiRequest("Explain simply.",
            "What is photosynthesis?", 400, "Plants make food from sunlight, water and air.");
    private static final String KEY = "sk-ant-test-0000000000000000abcd";

    @DynamicPropertySource
    static void encryptionKey(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.payments.encryption-key", () -> Base64.getEncoder().encodeToString(key));
    }

    @Autowired private AiService ai;
    @Autowired private AiSettingsRepository settingsRepository;
    @Autowired private AiUsageRepository usageRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("off by default, sample answers, 3000 a month (V62), student helper off")
    void offByDefault() {
        school("PREMIUM");
        var status = as(ai::status);
        assertThat(status.inPlan()).isTrue();
        assertThat(status.staffOn()).isFalse();
        assertThat(status.studentHelperOn()).isFalse();
        assertThat(status.simulated()).isTrue();
        assertThat(status.remaining()).isEqualTo(3000);
        assertUnavailable(AiFeature.QUESTIONS, TEACHER);
        assertUnavailable(AiFeature.EXPLAIN, STUDENT);
    }

    @Test
    @DisplayName("switched on: the sample answer comes back and one usage row is kept, with no user or text")
    void answersAndRecords() {
        school("STANDARD");
        as(() -> ai.change(request(true, false, 300)));
        assertThat(run(AiFeature.QUESTIONS, TEACHER)).isEqualTo("1. What do plants need for photosynthesis?");

        var rows = as(() -> usageRepository.findAll());
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.getPortal()).isEqualTo(AiPortal.TEACHER);
            assertThat(row.getFeature()).isEqualTo(AiFeature.QUESTIONS);
            assertThat(row.getOutcome()).isEqualTo(AiUsage.Outcome.OK);
            assertThat(row.isSimulated()).isTrue();
        });
        assertThat(as(ai::settings).usage()).extracting(PortalUse::portal, PortalUse::ok)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("TEACHER", 1),
                        org.assertj.core.groups.Tuple.tuple("PRINCIPAL", 0),
                        org.assertj.core.groups.Tuple.tuple("STUDENT", 0));
        assertThat(as(ai::status).remaining()).isEqualTo(299);
    }

    @Test
    @DisplayName("the usage record has no field for a user, a name or any text")
    void usageHoldsNothingPersonal() {
        assertThat(Arrays.stream(AiUsage.class.getDeclaredFields())
                .filter(f -> !Modifier.isStatic(f.getModifiers())).map(Field::getName))
                .containsExactlyInAnyOrder("portal", "feature", "outcome", "simulated", "usedOn");
    }

    @Test
    @DisplayName("the student helper has its own switch: staff tools on does not switch it on")
    void studentHelperSwitch() {
        school("PREMIUM");
        as(() -> ai.change(request(true, false, 300)));
        assertThatThrownBy(() -> run(AiFeature.EXPLAIN, STUDENT)).hasMessageContaining("study helper is switched off");

        as(() -> ai.change(request(false, true, 300)));
        assertThat(run(AiFeature.EXPLAIN, STUDENT)).isEqualTo("Plants make food from sunlight, water and air.");
        assertUnavailable(AiFeature.QUESTIONS, TEACHER);
    }

    @Test
    @DisplayName("the monthly limit stops the next request")
    void limit() {
        school("PREMIUM");
        as(() -> ai.change(request(true, false, 1)));
        run(AiFeature.QUESTIONS, TEACHER);
        assertThatThrownBy(() -> run(AiFeature.QUESTIONS, TEACHER)).hasMessageContaining("1 AI requests are used up");
    }

    @Test
    @DisplayName("a phone number is not sent; the stop is recorded and does not count")
    void blocked() {
        school("PREMIUM");
        as(() -> ai.change(request(false, true, 300)));
        AiRequest withPhone = new AiRequest("Explain simply.", "call me on 9845012345", 400, "x");
        assertThatThrownBy(() -> run(AiFeature.EXPLAIN, withPhone))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_BLOCKED));
        assertThat(as(() -> usageRepository.findAll())).singleElement()
                .satisfies(row -> assertThat(row.getOutcome()).isEqualTo(AiUsage.Outcome.BLOCKED));
        assertThat(as(ai::status).remaining()).isEqualTo(300);
    }

    @Test
    @DisplayName("the school's key is stored encrypted and only its last 4 are shown; removing it goes back to samples")
    void keyNeverShown() {
        school("PREMIUM");
        assertThatThrownBy(() -> as(() -> ai.change(new AiSettingsRequest(true, AiSettings.Mode.ANTHROPIC, false, 300,
                null, null)))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> as(() -> ai.change(new AiSettingsRequest(true, AiSettings.Mode.SIMULATED, false, 300,
                "not-a-key-at-all-12345", null)))).hasMessageContaining("sk-ant-");

        var view = as(() -> ai.change(new AiSettingsRequest(true, AiSettings.Mode.ANTHROPIC, false, 300, KEY, null)));
        assertThat(view.keySaved()).isTrue();
        assertThat(view.keyLast4()).isEqualTo("abcd");
        assertThat(view.mode()).isEqualTo(AiSettings.Mode.ANTHROPIC);
        assertThat(view.toString()).doesNotContain(KEY);
        String stored = as(() -> settingsRepository.findFirstByOrderByIdAsc().orElseThrow().getApiKeyEnc());
        assertThat(stored).isNotBlank().doesNotContain(KEY);

        var removed = as(() -> ai.change(new AiSettingsRequest(true, AiSettings.Mode.SIMULATED, false, 300, null, true)));
        assertThat(removed.keySaved()).isFalse();
        assertThat(removed.keyLast4()).isNull();
        assertThat(as(ai::status).simulated()).isTrue();
    }

    @Test
    @DisplayName("a plan without AI cannot switch it on, and its requests are refused")
    void notInPlan() {
        school("STARTER");
        assertThat(as(ai::status).inPlan()).isFalse();
        assertThatThrownBy(() -> as(() -> ai.change(request(true, false, 300))))
                .hasMessageContaining("Standard and Premium");
        assertUnavailable(AiFeature.QUESTIONS, TEACHER);
    }

    // =====================================================================

    private AiSettingsRequest request(boolean staff, boolean student, int limit) {
        return new AiSettingsRequest(staff, AiSettings.Mode.SIMULATED, student, limit, null, null);
    }

    private void assertUnavailable(AiFeature feature, AiRequest request) {
        assertThatThrownBy(() -> run(feature, request))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_UNAVAILABLE));
    }

    private String run(AiFeature feature, AiRequest request) {
        return TenantContext.runAs(schoolId, () -> ai.complete(feature, request));
    }

    private void school(String planCode) {
        TenantContext.clear();
        var plan = planRepository.findByCode(planCode).orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("AI " + u, "AI" + u, "ai" + u, plan)).getId();
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }
}

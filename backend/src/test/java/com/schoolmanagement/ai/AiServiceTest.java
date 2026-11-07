package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiNoticeRequest;
import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.AiUsageEntry;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The AI assistant's rules (owner, 2026-11-07), on the simulated provider: off until switched on, a
 * monthly limit, nothing personal sent, and a log with no text in it.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AI assistant")
class AiServiceTest {

    private static final AiRequest NOTICE = new AiRequest("Write a short school notice.",
            "School closed on Friday for Diwali", false, 400, "Dear parents, the school is closed on Friday for Diwali.");

    @Autowired private AiService ai;
    @Autowired private AiNoticeService notices;
    @Autowired private AiHelpService help;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("AI " + u, "AI" + u, "ai" + u, premium)).getId();
        });
        signIn();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("off until the school switches it on; simulated, so nothing leaves")
    void offByDefault() {
        var status = as(ai::status);
        assertThat(status.enabled()).isFalse();
        assertThat(status.monthlyLimit()).isEqualTo(300);
        assertThat(status.provider()).isEqualTo("simulated");
        assertThat(status.external()).isFalse();
        assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> ai.complete(AiFeature.NOTICE, NOTICE)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_UNAVAILABLE));
    }

    @Test
    @DisplayName("switched on: the answer comes back and one line is logged, without the text")
    void answersAndLogs() {
        as(() -> ai.change(new AiSettingsRequest(true, 300)));
        String text = TenantContext.runAs(schoolId, () -> ai.complete(AiFeature.NOTICE, NOTICE));
        assertThat(text).isEqualTo("Dear parents, the school is closed on Friday for Diwali.");

        List<AiUsageEntry> log = as(() -> ai.log(0, 20)).content();
        assertThat(log).singleElement().satisfies(entry -> {
            assertThat(entry.feature()).isEqualTo("NOTICE");
            assertThat(entry.outcome()).isEqualTo("OK");
            assertThat(entry.userName()).isEqualTo("Meena Rao");
            assertThat(entry.charsSent()).isEqualTo(NOTICE.charsSent());
            assertThat(entry.charsReceived()).isEqualTo(text.length());
            assertThat(entry.toString()).doesNotContain("Diwali");
        });
        assertThat(as(ai::status).usedThisMonth()).isEqualTo(1);
    }

    @Test
    @DisplayName("the monthly limit stops the next request")
    void limit() {
        as(() -> ai.change(new AiSettingsRequest(true, 1)));
        TenantContext.runAs(schoolId, () -> ai.complete(AiFeature.NOTICE, NOTICE));
        assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> ai.complete(AiFeature.NOTICE, NOTICE)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("1 AI requests are used up");
    }

    @Test
    @DisplayName("a phone number is not sent; the stop is logged and does not count")
    void blocked() {
        as(() -> ai.change(new AiSettingsRequest(true, 300)));
        AiRequest withPhone = new AiRequest("Write a short school notice.", "Call 9845012345 for details", false, 400, "x");
        assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> ai.complete(AiFeature.NOTICE, withPhone)))
                .isInstanceOfSatisfying(AiException.class, e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AI_BLOCKED));
        assertThat(as(() -> ai.log(0, 20)).content()).singleElement()
                .satisfies(entry -> assertThat(entry.outcome()).isEqualTo("BLOCKED"));
        assertThat(as(ai::status).usedThisMonth()).isZero();
    }

    @Test
    @DisplayName("the notice writer answers in Kannada, through the same rules and log")
    void noticeInKannada() {
        as(() -> ai.change(new AiSettingsRequest(true, 300)));
        var draft = TenantContext.runAs(schoolId, () -> notices.draft(new AiNoticeRequest(
                AiNoticeService.Mode.WRITE, AiNoticeService.Language.KANNADA, "School closed on Friday", null, null)));
        assertThat(draft.title()).isEqualTo("ಶುಕ್ರವಾರ ಶಾಲೆಗೆ ರಜೆ");
        assertThat(draft.content()).startsWith("ಆತ್ಮೀಯ ಪೋಷಕರೇ");
        assertThat(as(() -> ai.log(0, 20)).content()).singleElement()
                .satisfies(entry -> assertThat(entry.feature()).isEqualTo("NOTICE"));
    }

    @Test
    @DisplayName("help answers from the guide; a question the guide does not cover uses no request")
    void help() {
        as(() -> ai.change(new AiSettingsRequest(true, 300)));
        var found = TenantContext.runAs(schoolId, () -> this.help.answer("How do I print ID cards?"));
        assertThat(found.found()).isTrue();
        assertThat(found.answer()).contains("ID cards");
        assertThat(found.sources()).first().satisfies(s -> assertThat(s.id()).isEqualTo("id-cards"));

        var missing = TenantContext.runAs(schoolId, () -> this.help.answer("weather tomorrow"));
        assertThat(missing.found()).isFalse();
        assertThat(as(ai::status).usedThisMonth()).isEqualTo(1);
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private void signIn() {
        Long userId = as(() -> {
            var role = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow();
            User user = new User(schoolId, "admin+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Meena", "Rao");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal principal = UserPrincipal.from(
                as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}

package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.AiSettingsView;
import com.schoolmanagement.ai.dto.AiDtos.AiStatus;
import com.schoolmanagement.ai.dto.AiDtos.PortalUse;
import com.schoolmanagement.ai.provider.AiProviderException;
import com.schoolmanagement.ai.provider.AiReply;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.ai.provider.AnthropicAiProvider;
import com.schoolmanagement.ai.provider.SimulatedAiProvider;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.online.SecretBox;
import com.schoolmanagement.platform.plan.PlanFeature;
import com.schoolmanagement.platform.plan.PlanGuard;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The one way to ask the AI (owner, 2026-11-28), for the Teacher, Principal and Student portals only.
 *
 * <p>Every request: the plan must include AI; the right switch must be on (the student helper has its own, off by
 * default); the month's limit must not be reached; the guard must find no email, phone or Aadhaar number. Then the
 * school's own key is used, or sample answers when none is saved. One usage row is kept per request: the portal,
 * the feature, how it ended and the date. Never the user or the text. At most {@value AiConcurrencyGate#PER_SCHOOL}
 * requests run at once per school ({@link AiConcurrencyGate}).
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    /** A blocked request never left the server, so it does not use up the month's allowance. */
    private static final Set<AiUsage.Outcome> COUNTED = Set.of(
            AiUsage.Outcome.OK, AiUsage.Outcome.FAILED, AiUsage.Outcome.REFUSED);

    private final AiSettingsRepository settings;
    private final AiUsageRepository usage;
    private final SimulatedAiProvider simulated;
    private final AnthropicAiProvider anthropic;
    private final SecretBox secrets;
    private final SchoolClock clock;
    private final PlanGuard planGuard;
    private final AiConcurrencyGate gate;

    public AiService(AiSettingsRepository settings, AiUsageRepository usage, SimulatedAiProvider simulated,
                     AnthropicAiProvider anthropic, SecretBox secrets, SchoolClock clock, PlanGuard planGuard,
                     AiConcurrencyGate gate) {
        this.gate = gate;
        this.settings = settings;
        this.usage = usage;
        this.simulated = simulated;
        this.anthropic = anthropic;
        this.secrets = secrets;
        this.clock = clock;
        this.planGuard = planGuard;
    }

    // =====================================================================
    // Status and settings
    // =====================================================================

    @Transactional(readOnly = true)
    public AiStatus status() {
        AiSettings current = current();
        boolean inPlan = planGuard.has(PlanFeature.AI);
        return new AiStatus(inPlan, inPlan && current.isEnabled(), inPlan && current.isStudentHelperOn(),
                isSimulated(current), Math.max(0, current.getMonthlyLimit() - usedThisMonth()));
    }

    @Transactional(readOnly = true)
    public AiSettingsView settings() {
        AiSettings current = current();
        LocalDate today = clock.today();
        Map<AiPortal, int[]> counts = new EnumMap<>(AiPortal.class);
        for (AiPortal portal : AiPortal.values()) {
            counts.put(portal, new int[AiUsage.Outcome.values().length]);
        }
        for (Object[] row : usage.countByPortal(today.withDayOfMonth(1), today.withDayOfMonth(today.lengthOfMonth()))) {
            counts.get((AiPortal) row[0])[((AiUsage.Outcome) row[1]).ordinal()] += ((Number) row[2]).intValue();
        }
        List<PortalUse> rows = new ArrayList<>();
        counts.forEach((portal, c) -> rows.add(new PortalUse(portal.name(), c[AiUsage.Outcome.OK.ordinal()],
                c[AiUsage.Outcome.FAILED.ordinal()], c[AiUsage.Outcome.BLOCKED.ordinal()],
                c[AiUsage.Outcome.REFUSED.ordinal()])));
        return new AiSettingsView(planGuard.has(PlanFeature.AI), current.isEnabled(), current.getMode(),
                current.getApiKeyEnc() != null, current.getApiKeyLast4(), secrets.isConfigured(),
                isSimulated(current) ? SimulatedAiProvider.MODEL : anthropic.model(),
                current.isStudentHelperOn(), current.getMonthlyLimit(), usedThisMonth(), rows);
    }

    @Transactional
    public AiSettingsView change(AiSettingsRequest request) {
        AiSettings current = settings.findFirstByOrderByIdAsc().orElseGet(AiSettings::defaults);
        if ((request.enabled() || request.studentHelperOn()) && !planGuard.has(PlanFeature.AI)) {
            throw AiException.notInPlan();
        }
        if (Boolean.TRUE.equals(request.removeKey())) {
            current.forgetKey();
        }
        String key = request.apiKey() == null ? "" : request.apiKey().trim();
        if (!key.isEmpty()) {
            if (!secrets.isConfigured()) {
                throw new BusinessRuleException(
                        "A key can be saved only after PAYMENTS_ENCRYPTION_KEY is set on the server");
            }
            if (!key.startsWith("sk-ant-") || key.length() < 20) {
                throw new BusinessRuleException("An Anthropic key starts with sk-ant-");
            }
            current.storeKey(secrets.encrypt(key), key.substring(key.length() - 4));
        }
        if (request.mode() == AiSettings.Mode.ANTHROPIC && current.getApiKeyEnc() == null) {
            throw new BusinessRuleException("Save the school's Anthropic key before leaving sample answers");
        }
        current.change(request.enabled(), request.mode(), request.studentHelperOn(), request.monthlyLimit());
        settings.save(current);
        return settings();
    }

    // =====================================================================
    // The one way to ask the AI
    // =====================================================================

    /** Not one transaction on purpose: the usage row is kept even when the AI service fails. */
    public String complete(AiFeature feature, AiRequest request) {
        AiSettings current = current();
        if (!planGuard.has(PlanFeature.AI)) {
            throw AiException.notInPlan();
        }
        boolean student = feature.portal() == AiPortal.STUDENT;
        if (student && !current.isStudentHelperOn()) {
            throw AiException.studentHelperOff();
        }
        if (!student && !current.isEnabled()) {
            throw AiException.switchedOff();
        }
        if (usedThisMonth() >= current.getMonthlyLimit()) {
            throw AiException.limitReached(current.getMonthlyLimit());
        }
        boolean sample = isSimulated(current);
        List<String> found = AiRequestGuard.findings(request.user());
        if (!found.isEmpty()) {
            record(feature, AiUsage.Outcome.BLOCKED, sample);
            throw AiException.blocked(student ? AiRequestGuard.studentMessage(found) : AiRequestGuard.message(found));
        }
        Long schoolId = TenantContext.require();
        if (!gate.tryEnter(schoolId)) {
            throw AiException.busy();
        }
        try {
            AiReply reply = sample
                    ? simulated.complete(request, null)
                    : anthropic.complete(request, secrets.decrypt(current.getApiKeyEnc()));
            record(feature, AiUsage.Outcome.OK, sample);
            return reply.text();
        } catch (AiProviderException e) {
            boolean refused = e.kind() == AiProviderException.Kind.REFUSED;
            record(feature, refused ? AiUsage.Outcome.REFUSED : AiUsage.Outcome.FAILED, sample);
            log.warn("AI request for {} did not succeed: {}", feature, e.getMessage());
            throw refused ? AiException.refused(e.kind().message()) : AiException.serviceDown(e.kind().message());
        } finally {
            gate.leave(schoolId);
        }
    }

    // =====================================================================

    private AiSettings current() {
        return settings.findFirstByOrderByIdAsc().orElseGet(AiSettings::defaults);
    }

    private boolean isSimulated(AiSettings current) {
        return current.getMode() != AiSettings.Mode.ANTHROPIC || current.getApiKeyEnc() == null
                || !secrets.isConfigured();
    }

    private int usedThisMonth() {
        LocalDate today = clock.today();
        return (int) usage.countByUsedOnBetweenAndOutcomeIn(today.withDayOfMonth(1),
                today.withDayOfMonth(today.lengthOfMonth()), COUNTED);
    }

    private void record(AiFeature feature, AiUsage.Outcome outcome, boolean sample) {
        usage.save(new AiUsage(feature, outcome, sample, clock.today()));
    }
}

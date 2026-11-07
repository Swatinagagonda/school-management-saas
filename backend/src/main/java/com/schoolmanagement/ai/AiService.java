package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.ai.dto.AiDtos.AiStatus;
import com.schoolmanagement.ai.dto.AiDtos.AiUsageEntry;
import com.schoolmanagement.ai.provider.AiProvider;
import com.schoolmanagement.ai.provider.AiProviderException;
import com.schoolmanagement.ai.provider.AiReply;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.plan.PlanFeature;
import com.schoolmanagement.platform.plan.PlanGuard;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Every AI request goes through here, whichever feature asks and whichever
 * provider answers (owner, 2026-11-07):
 * <ol>
 *   <li>the school has switched the AI on;</li>
 *   <li>this month's limit is not used up;</li>
 *   <li>the text passes {@link AiRequestGuard} -- nothing personal leaves;</li>
 *   <li>the provider answers;</li>
 *   <li>one line goes in the log: who, what for, how much, how it ended -- never the text.</li>
 * </ol>
 * The answer only ever fills a text box. Saving or sending stays with a person.
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    /** What counts towards the monthly limit: everything that left (or tried to). */
    private static final Set<AiUsage.Outcome> COUNTED = Set.of(
            AiUsage.Outcome.OK, AiUsage.Outcome.FAILED, AiUsage.Outcome.REFUSED);

    private final AiProvider provider;
    private final AiSettingsRepository settings;
    private final AiUsageRepository usage;
    private final SchoolClock clock;
    private final CurrentUser currentUser;
    private final UserRepository users;
    private final PlanGuard planGuard;

    public AiService(AiProvider provider, AiSettingsRepository settings, AiUsageRepository usage, SchoolClock clock,
                     CurrentUser currentUser, UserRepository users, PlanGuard planGuard) {
        this.planGuard = planGuard;
        this.provider = provider;
        this.settings = settings;
        this.usage = usage;
        this.clock = clock;
        this.currentUser = currentUser;
        this.users = users;
    }

    // =====================================================================
    // Status and settings
    // =====================================================================

    @Transactional(readOnly = true)
    public AiStatus status() {
        AiSettings current = current();
        boolean inPlan = planGuard.has(PlanFeature.AI);
        return new AiStatus(current.isEnabled() && inPlan, inPlan, usedThisMonth(), current.getMonthlyLimit(),
                provider.name(), providerLabel(), provider.external());
    }

    @Transactional
    public AiStatus change(AiSettingsRequest request) {
        AiSettings current = settings.findFirstByOrderByIdAsc().orElseGet(AiSettings::defaults);
        current.change(request.enabled(), request.monthlyLimit());
        settings.save(current);
        return status();
    }

    @Transactional(readOnly = true)
    public PageResponse<AiUsageEntry> log(int page, int size) {
        return PageResponse.from(usage.findAllByOrderByIdDesc(PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100))),
                u -> new AiUsageEntry(u.getId(), u.getUsedOn(), u.getUserName(), u.getFeature().name(), u.getProvider(),
                        u.getModel(), u.getCharsSent(), u.getCharsReceived(), u.getOutcome().name()));
    }

    // =====================================================================
    // The one way to ask the AI
    // =====================================================================

    /**
     * Asks the AI, after every check, and logs the request.
     *
     * <p>Not one transaction: the log line must stay even when the provider
     * fails, so each save stands on its own.
     */
    public String complete(AiFeature feature, AiRequest request) {
        AiSettings current = current();
        planGuard.requireFeature(PlanFeature.AI);
        if (!current.isEnabled()) {
            throw AiException.switchedOff();
        }
        if (usedThisMonth() >= current.getMonthlyLimit()) {
            throw AiException.limitReached(current.getMonthlyLimit());
        }
        List<String> found = AiRequestGuard.findings(request.user());
        if (!found.isEmpty()) {
            record(feature, request, null, AiUsage.Outcome.BLOCKED, 0);
            throw AiException.blocked(AiRequestGuard.message(found));
        }
        try {
            AiReply reply = provider.complete(request);
            record(feature, request, reply.model(), AiUsage.Outcome.OK, reply.text().length());
            return reply.text();
        } catch (AiProviderException e) {
            boolean refused = e.kind() == AiProviderException.Kind.REFUSED;
            record(feature, request, provider.modelFor(request),
                    refused ? AiUsage.Outcome.REFUSED : AiUsage.Outcome.FAILED, 0);
            log.warn("AI request for {} via {} did not succeed: {}", feature, provider.name(), e.getMessage());
            throw refused ? AiException.refused(e.kind().message()) : AiException.serviceDown(e.kind().message());
        }
    }

    // =====================================================================

    private AiSettings current() {
        return settings.findFirstByOrderByIdAsc().orElseGet(AiSettings::defaults);
    }

    private int usedThisMonth() {
        LocalDate today = clock.today();
        return (int) usage.countByUsedOnBetweenAndOutcomeIn(today.withDayOfMonth(1),
                today.withDayOfMonth(today.lengthOfMonth()), COUNTED);
    }

    private void record(AiFeature feature, AiRequest request, String model, AiUsage.Outcome outcome, int received) {
        Long userId = currentUser.id();
        String name = userId == null ? null : users.findById(userId).map(user -> user.fullName()).orElse(null);
        usage.save(new AiUsage(userId, name, feature, provider.name(), model, request.charsSent(), received, outcome,
                clock.today()));
    }

    private String providerLabel() {
        return switch (provider.name()) {
            case "gemini" -> "Google Gemini";
            case "anthropic" -> "Anthropic Claude";
            default -> "Simulated (for testing: nothing leaves this computer)";
        };
    }
}

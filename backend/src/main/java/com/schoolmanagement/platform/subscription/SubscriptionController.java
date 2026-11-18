package com.schoolmanagement.platform.subscription;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.settings.PlatformSettingsService;
import com.schoolmanagement.tenant.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** The school's own plan status, for the warnings and the read-only banner (owner, 2026-11-07). */
@RestController
@RequestMapping("/api/v1/subscription")
@Tag(name = "Subscription", description = "This school's plan: when it ends, and whether it is read-only")
public class SubscriptionController {

    /**
     * @param warn whether "Your plan ends in N days" should show: within the warning days of the end
     */
    public record SubscriptionStatus(SubscriptionState.Phase phase, String planName, LocalDate endsOn,
                                     Integer daysLeft, LocalDate readOnlyFrom, boolean warn) {
    }

    private final SchoolRepository schools;
    private final SubscriptionGate gate;
    private final PlatformSettingsService settings;

    public SubscriptionController(SchoolRepository schools, SubscriptionGate gate, PlatformSettingsService settings) {
        this.schools = schools;
        this.gate = gate;
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated() and !principal.platformUser")
    @Transactional(readOnly = true)
    @Operation(summary = "This school's plan status: phase, end date, days left, read-only from")
    public SubscriptionStatus status() {
        Long id = TenantContext.require();
        School school = schools.findById(id).orElseThrow(() -> ResourceNotFoundException.of("School", id));
        SubscriptionState state = gate.stateOf(school);
        int warning = settings.current().getWarningDays();
        boolean warn = state.daysLeft() != null
                && (state.phase() == SubscriptionState.Phase.EXPIRED
                || ((state.phase() == SubscriptionState.Phase.TRIAL || state.phase() == SubscriptionState.Phase.ACTIVE)
                && state.daysLeft() <= warning));
        return new SubscriptionStatus(state.phase(), school.getPlan().getName(), state.endsOn(), state.daysLeft(),
                state.readOnlyFrom(), warn);
    }
}

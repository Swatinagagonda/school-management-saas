package com.schoolmanagement.marketing;

import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanFeature;
import com.schoolmanagement.platform.plan.PlanRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;

/**
 * The plans, for the main page's Plans section (owner, 2026-11-09): names,
 * limits and features exactly as the Super Admin set them, so the page never
 * says what the app does not do. No prices: the page shows "Price coming
 * soon" until the owner decides them. Public, read-only, cached briefly.
 */
@RestController
@Tag(name = "Plans (public)", description = "The plans shown on the main page")
public class PublicPlansController {

    /** One plan as the main page shows it. A null limit means none is set. */
    public record PublicPlan(String code, String name, Integer maxStudents, Integer maxStaff, int maxCampuses,
                             List<String> features) {
    }

    private final PlanRepository plans;

    public PublicPlansController(PlanRepository plans) {
        this.plans = plans;
    }

    @GetMapping("/api/v1/public/plans")
    @Transactional(readOnly = true)
    @Operation(summary = "The active plans: names, limits and features (no prices)")
    public ResponseEntity<List<PublicPlan>> plans() {
        List<PublicPlan> out = plans.findAll().stream()
                .filter(Plan::isActive)
                .sorted(Comparator.comparingInt(Plan::getDisplayOrder))
                .map(p -> new PublicPlan(p.getCode(), p.getName(), p.getMaxStudents(), p.getMaxStaff(), p.getMaxCampuses(),
                        p.getFeatures().stream().sorted().map(PlanFeature::label).toList()))
                .toList();
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(out);
    }
}

package com.schoolmanagement.platform.admin;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanFeature;
import com.schoolmanagement.platform.plan.PlanRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Super Admin, Plans (owner, 2026-11-07): each plan's price, limits and
 * feature switches, kept in the database. Only a platform account holding
 * platform:manage may read or change them; a school never can.
 */
@RestController
@RequestMapping("/api/v1/platform/plans")
@PreAuthorize(PlatformAccess.SUPER_ADMIN)
@Tag(name = "Super Admin: plans", description = "Plan prices, limits and feature switches")
public class PlatformPlanController {

    public record PlanView(String code, String name, long priceMinor, String currency, Integer maxStudents,
                           Integer maxStaff, int maxCampuses, Set<PlanFeature> features, boolean active) {

        static PlanView of(Plan p) {
            return new PlanView(p.getCode(), p.getName(), p.getPriceMinor(), p.getCurrency(), p.getMaxStudents(),
                    p.getMaxStaff(), p.getMaxCampuses(), p.getFeatures(), p.isActive());
        }
    }

    /**
     * @param maxStudents null for no limit
     * @param maxStaff    null for no limit
     */
    public record PlanUpdate(@NotBlank @Size(max = 60) String name,
                             @NotNull @Min(0) Long priceMinor,
                             @Min(0) Integer maxStudents,
                             @Min(0) Integer maxStaff,
                             @NotNull @Min(1) @Max(100) Integer maxCampuses,
                             @NotNull Set<PlanFeature> features) {
    }

    private final PlanRepository plans;

    public PlatformPlanController(PlanRepository plans) {
        this.plans = plans;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Every plan with its limits and features")
    public List<PlanView> list() {
        return plans.findAll().stream()
                .sorted(Comparator.comparingInt(Plan::getDisplayOrder))
                .map(PlanView::of)
                .toList();
    }

    @PutMapping("/{code}")
    @Transactional
    @Operation(summary = "Change a plan's name, price, limits and features")
    public PlanView update(@PathVariable String code, @Valid @RequestBody PlanUpdate update) {
        Plan plan = plans.findByCode(code).orElseThrow(() -> ResourceNotFoundException.of("Plan", code));
        plan.setName(update.name().trim());
        plan.setPriceMinor(update.priceMinor());
        plan.setMaxStudents(update.maxStudents());
        plan.setMaxStaff(update.maxStaff());
        plan.setMaxCampuses(update.maxCampuses());
        plan.setFeatures(update.features().isEmpty() ? EnumSet.noneOf(PlanFeature.class) : EnumSet.copyOf(update.features()));
        return PlanView.of(plans.save(plan));
    }
}

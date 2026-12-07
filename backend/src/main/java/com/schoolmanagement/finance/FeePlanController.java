package com.schoolmanagement.finance;

import com.schoolmanagement.finance.dto.PlanSettings;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Payment plans (owner, 2026-12-07): the school's plans, read by whoever sees fees, changed under Fee setup. */
@RestController
@RequestMapping("/api/v1/fees/plans")
@Tag(name = "Payment plans", description = "Monthly, two terms or yearly, for class fee lists of yearly amounts")
public class FeePlanController {

    private final FeePlanService service;

    public FeePlanController(FeePlanService service) {
        this.service = service;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "The plans the school allows, the default, billing months and term dates")
    public ResponseEntity<PlanSettings> settings() {
        return ResponseEntity.ok(service.settings());
    }

    @GetMapping("/students/{studentId}")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "A student's payment plan: the plan, the year to pay, an own plan's parts")
    public ResponseEntity<com.schoolmanagement.finance.dto.StudentPlan.View> studentPlan(
            @org.springframework.web.bind.annotation.PathVariable java.util.UUID studentId) {
        return ResponseEntity.ok(service.studentPlan(studentId));
    }

    /** Chosen at admission by whoever makes the first bill (owner, 2026-12-07): the same rule as the first bill. */
    @PutMapping("/students/{studentId}")
    @PreAuthorize(FeeController.FIRST_BILL)
    @Operation(summary = "Choose a student's plan: a school plan, or an own plan whose parts add up to the year")
    public ResponseEntity<com.schoolmanagement.finance.dto.StudentPlan.View> choose(
            @org.springframework.web.bind.annotation.PathVariable java.util.UUID studentId,
            @Valid @RequestBody com.schoolmanagement.finance.dto.StudentPlan.Choice choice) {
        return ResponseEntity.ok(service.choose(studentId, choice));
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Change the school's payment plans")
    public ResponseEntity<PlanSettings> update(@Valid @RequestBody PlanSettings request) {
        return ResponseEntity.ok(service.update(request));
    }
}

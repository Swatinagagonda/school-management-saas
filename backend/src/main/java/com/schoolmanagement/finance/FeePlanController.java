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

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Change the school's payment plans")
    public ResponseEntity<PlanSettings> update(@Valid @RequestBody PlanSettings request) {
        return ResponseEntity.ok(service.update(request));
    }
}

package com.schoolmanagement.performance;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Student performance (owner, 2026-12-16): read-only views by role, behind performance:read. */
@RestController
@RequestMapping("/api/v1/performance")
public class PerformanceController {

    private final PerformanceService service;

    public PerformanceController(PerformanceService service) {
        this.service = service;
    }

    @GetMapping("/school")
    @PreAuthorize("hasAuthority('performance:read')")
    @Operation(summary = "The whole school by class this year: attendance, how many are below the minimum, published exam averages")
    public PerformanceService.SchoolView school() {
        return service.school();
    }
}

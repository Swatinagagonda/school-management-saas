package com.schoolmanagement.dashboard;

import com.schoolmanagement.dashboard.dto.DashboardResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The administrator dashboard, scoped to the caller's school. */
@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "Operational summary of your school")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/admin")
    @PreAuthorize("hasAuthority('dashboard:admin')")
    @Operation(summary = "Administrator dashboard; every figure is a live query")
    public ResponseEntity<DashboardResponse> admin() {
        return ResponseEntity.ok(dashboardService.forCurrentSchool());
    }
}

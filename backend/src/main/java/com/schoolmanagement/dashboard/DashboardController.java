package com.schoolmanagement.dashboard;

import com.schoolmanagement.dashboard.dto.ClassBoard;
import com.schoolmanagement.dashboard.dto.ClassFees;
import com.schoolmanagement.dashboard.dto.DashboardResponse;
import com.schoolmanagement.dashboard.dto.MoneyFigures;
import com.schoolmanagement.dashboard.dto.PeopleFigures;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** The administrator dashboard, scoped to the caller's school. */
@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "Operational summary of your school")
public class DashboardController {

    private final DashboardService dashboardService;
    private final DashboardFiguresService figures;

    public DashboardController(DashboardService dashboardService, DashboardFiguresService figures) {
        this.dashboardService = dashboardService;
        this.figures = figures;
    }

    @GetMapping("/admin")
    @PreAuthorize("hasAuthority('dashboard:admin')")
    @Operation(summary = "Administrator dashboard; every figure is a live query")
    public ResponseEntity<DashboardResponse> admin() {
        return ResponseEntity.ok(dashboardService.forCurrentSchool());
    }

    // dashboard:finance (V68): the school's money on the dashboard is "Full school figures". The principal and the
    // accountant hold it; a school admin has it only when the principal chooses it under Admin access.
    @GetMapping("/money")
    @PreAuthorize("hasAuthority('dashboard:finance')")
    @Operation(summary = "Income and expenses today, this month and this financial year; dues; twelve months for the charts")
    public ResponseEntity<MoneyFigures> money() {
        return ResponseEntity.ok(figures.money());
    }

    @GetMapping("/students")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Active students by gender, and their parents with and without a portal login")
    public ResponseEntity<PeopleFigures.Students> students() {
        return ResponseEntity.ok(figures.students());
    }

    @GetMapping("/staff")
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "Active staff by gender")
    public ResponseEntity<PeopleFigures.Staff> staff() {
        return ResponseEntity.ok(figures.staff());
    }

    @GetMapping("/classes")
    @PreAuthorize("hasAuthority('attendance:read')")
    @Operation(summary = "Every section's strength and register for a day (today by default)")
    public ResponseEntity<ClassBoard> classes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(figures.classes(date));
    }

    @GetMapping("/my-collection")
    @PreAuthorize("hasAuthority('dashboard:own_collection')")
    @Operation(summary = "Self collection: only the fees I collected, today, this month and this year")
    public ResponseEntity<com.schoolmanagement.dashboard.dto.MyCollection> myCollection(
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            com.schoolmanagement.security.UserPrincipal principal) {
        return ResponseEntity.ok(figures.myCollection(principal.getId()));
    }

    @GetMapping("/class-fees")
    @PreAuthorize("hasAuthority('dashboard:finance')")
    @Operation(summary = "One billing month's fees per section (this month by default)")
    public ResponseEntity<ClassFees> classFees(@RequestParam(required = false) String month) {
        return ResponseEntity.ok(figures.classFees(month));
    }
}

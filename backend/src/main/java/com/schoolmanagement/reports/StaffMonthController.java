package com.schoolmanagement.reports;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Staff attendance for one month, staff down and days across (owner, 2026-11-06). Read only. */
@RestController
@Tag(name = "Staff attendance", description = "Monthly attendance for staff")
public class StaffMonthController {

    private final StaffMonthService months;

    public StaffMonthController(StaffMonthService months) {
        this.months = months;
    }

    @GetMapping("/api/v1/staff-attendance/month")
    @PreAuthorize("hasAnyAuthority('staff_attendance:read', 'staff_attendance:mark')")
    @Operation(summary = "One month of staff attendance, with each person's percentage")
    public ResponseEntity<StaffMonthService.Month> month(@RequestParam String month) {
        return ResponseEntity.ok(months.month(month));
    }
}

package com.schoolmanagement.attendance.staff;

import com.schoolmanagement.attendance.staff.dto.CheckinSettingsRequest;
import com.schoolmanagement.attendance.staff.dto.CheckinSettingsResponse;
import com.schoolmanagement.attendance.staff.dto.MarkStaffDayRequest;
import com.schoolmanagement.attendance.staff.dto.ScanRequest;
import com.schoolmanagement.attendance.staff.dto.ScanResult;
import com.schoolmanagement.attendance.staff.dto.StaffDayBoard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Staff attendance: scanning ID cards, the register by hand, and the check-in
 * settings.
 *
 * <p>The client's address comes from the request as the server sees it. When
 * the application runs behind a reverse proxy, that proxy -- and only that
 * proxy -- must be trusted to pass the real address on, or every scan would
 * appear to come from the proxy.
 */
@RestController
@RequestMapping("/api/v1/staff-attendance")
@Tag(name = "Staff attendance", description = "Check-in by ID card, and the staff register")
public class StaffAttendanceController {

    private final StaffCheckinService service;

    public StaffAttendanceController(StaffCheckinService service) {
        this.service = service;
    }

    @PostMapping("/scan")
    @PreAuthorize("hasAuthority('staff_attendance:mark')")
    @Operation(summary = "Check in the holder of a scanned ID card: present, or late after the cutoff")
    public ResponseEntity<ScanResult> scan(@Valid @RequestBody ScanRequest request, HttpServletRequest http) {
        try {
            return ResponseEntity.ok(service.scan(request, http.getRemoteAddr()));
        } catch (DataIntegrityViolationException exception) {
            // Two phones scanned the same card at the same instant; the
            // constraint kept one row, and asking again reports it.
            return ResponseEntity.ok(service.scan(request, http.getRemoteAddr()));
        }
    }

    @GetMapping("/day")
    @PreAuthorize("hasAnyAuthority('staff_attendance:read', 'staff_attendance:mark')")
    @Operation(summary = "Every active staff member and their attendance for a day (today by default)")
    public ResponseEntity<StaffDayBoard> day(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(service.board(date));
    }

    @PutMapping("/day")
    @PreAuthorize("hasAuthority('staff_attendance:mark')")
    @Operation(summary = "Mark the staff register by hand, the fallback for anyone without a card")
    public ResponseEntity<StaffDayBoard> markDay(@Valid @RequestBody MarkStaffDayRequest request) {
        return ResponseEntity.ok(service.markDay(request));
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAnyAuthority('staff_attendance:read', 'staff_attendance:mark', 'school:configure')")
    @Operation(summary = "When late starts, and the network and location checks")
    public ResponseEntity<CheckinSettingsResponse> settings(HttpServletRequest http) {
        return ResponseEntity.ok(service.settingsFor(http.getRemoteAddr()));
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Change when late starts, and where scans must come from")
    public ResponseEntity<CheckinSettingsResponse> updateSettings(
            @Valid @RequestBody CheckinSettingsRequest request, HttpServletRequest http) {
        return ResponseEntity.ok(service.updateSettings(request, http.getRemoteAddr()));
    }
}

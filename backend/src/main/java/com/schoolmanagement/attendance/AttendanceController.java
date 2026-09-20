package com.schoolmanagement.attendance;

import com.schoolmanagement.attendance.dto.AttendanceRosterResponse;
import com.schoolmanagement.attendance.dto.AttendanceSummaryResponse;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceResponse;
import com.schoolmanagement.attendance.dto.PendingSectionResponse;
import com.schoolmanagement.attendance.dto.RegisterResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Daily attendance for the caller's school.
 *
 * <p>No school id parameter anywhere: the tenant comes from the verified
 * token, Hibernate filters every query by it, and a PostgreSQL policy enforces
 * the same rule independently.
 *
 * <p><strong>The permission annotations are not the whole authorisation
 * story.</strong> Every teacher holds {@code attendance:mark}, so
 * {@code @PreAuthorize} only establishes that the caller marks attendance
 * somewhere. {@link AttendanceAuthorizer}, called inside the service, decides
 * whether they may mark <em>this</em> section (ATT-9).
 */
@RestController
@RequestMapping("/api/v1/attendance")
@Tag(name = "Attendance", description = "Daily registers, monthly views and summaries")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @GetMapping("/roster")
    @PreAuthorize("hasAuthority('attendance:mark')")
    @Operation(summary = "The register for a section on a date, pre-filled with existing marks")
    public ResponseEntity<AttendanceRosterResponse> roster(
            @RequestParam UUID sectionId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        // Defaulting to today rather than requiring the parameter: the
        // overwhelmingly common case is marking this morning's register.
        return ResponseEntity.ok(
                attendanceService.roster(sectionId, date == null ? LocalDate.now() : date));
    }

    @PostMapping("/mark")
    @PreAuthorize("hasAuthority('attendance:mark')")
    @Operation(summary = "Record a whole register; re-submitting updates in place (ATT-3)")
    public ResponseEntity<MarkAttendanceResponse> mark(
            @Valid @RequestBody MarkAttendanceRequest request) {
        return ResponseEntity.ok(attendanceService.mark(request));
    }

    @GetMapping("/register")
    @PreAuthorize("hasAuthority('attendance:read')")
    @Operation(summary = "Monthly register: students as rows, days as columns (ATT-6)")
    public ResponseEntity<RegisterResponse> register(
            @RequestParam UUID sectionId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ResponseEntity.ok(attendanceService.register(sectionId, from, to));
    }

    @GetMapping("/summary/{studentId}")
    @PreAuthorize("hasAuthority('attendance:read')")
    @Operation(summary = "One student's attendance percentage over a date range (ATT-7)")
    public ResponseEntity<AttendanceSummaryResponse> summary(
            @PathVariable UUID studentId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ResponseEntity.ok(attendanceService.summary(studentId, from, to));
    }

    @GetMapping("/sections")
    @PreAuthorize("hasAuthority('attendance:read')")
    @Operation(summary = "Every section and whether its register has been taken for a date")
    public ResponseEntity<List<PendingSectionResponse>> sectionStatus(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        return ResponseEntity.ok(
                attendanceService.sectionStatus(date == null ? LocalDate.now() : date));
    }
}

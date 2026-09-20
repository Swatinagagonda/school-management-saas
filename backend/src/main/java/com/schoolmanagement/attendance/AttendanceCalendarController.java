package com.schoolmanagement.attendance;

import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.AttendanceSettingsResponse;
import com.schoolmanagement.attendance.dto.HolidayRequest;
import com.schoolmanagement.attendance.dto.HolidayResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The school calendar behind attendance: working days and holidays (ATT-5).
 *
 * <p>Reading is open to anyone who can read attendance -- a teacher needs to
 * know today is a holiday. Writing requires {@code academics:manage}: changing
 * the working week or declaring a holiday retroactively changes what every
 * attendance percentage means, which is an administrator's decision.
 */
@RestController
@RequestMapping("/api/v1/attendance")
@Tag(name = "Attendance calendar", description = "Working days, holidays and thresholds")
public class AttendanceCalendarController {

    private final AttendanceCalendarService calendarService;

    public AttendanceCalendarController(AttendanceCalendarService calendarService) {
        this.calendarService = calendarService;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('attendance:read')")
    @Operation(summary = "Working days, minimum percentage and override policy")
    public ResponseEntity<AttendanceSettingsResponse> settings() {
        return ResponseEntity.ok(calendarService.getSettings());
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Update attendance settings for the school")
    public ResponseEntity<AttendanceSettingsResponse> updateSettings(
            @Valid @RequestBody AttendanceSettingsRequest request) {
        return ResponseEntity.ok(calendarService.updateSettings(request));
    }

    @GetMapping("/holidays")
    @PreAuthorize("hasAuthority('attendance:read')")
    @Operation(summary = "Holidays in a date range")
    public ResponseEntity<List<HolidayResponse>> holidays(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        return ResponseEntity.ok(calendarService.listHolidays(from, to));
    }

    @PostMapping("/holidays")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Declare a holiday; omit the campus to close the whole school")
    public ResponseEntity<HolidayResponse> createHoliday(
            @Valid @RequestBody HolidayRequest request) {

        HolidayResponse created = calendarService.createHoliday(request);
        return ResponseEntity
                .created(URI.create("/api/v1/attendance/holidays/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/holidays/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Remove a holiday")
    public ResponseEntity<Void> deleteHoliday(@PathVariable UUID id) {
        calendarService.deleteHoliday(id);
        return ResponseEntity.noContent().build();
    }
}

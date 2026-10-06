package com.schoolmanagement.messaging;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.messaging.dto.MessagingDtos;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Parent alerts by SMS and WhatsApp (STEP 2G-a). The settings, the log and
 * sending again need {@code messaging:manage} (school admins); a guardian's
 * choices are recorded by whoever may edit the student.
 */
@RestController
@Tag(name = "Parent alerts", description = "SMS and WhatsApp alerts to parents: settings, message log")
public class MessagingController {

    private final MessagingService messaging;
    private final StudentService students;

    public MessagingController(MessagingService messaging, StudentService students) {
        this.messaging = messaging;
        this.students = students;
    }

    @GetMapping("/api/v1/messaging/settings")
    @PreAuthorize("hasAuthority('messaging:manage')")
    @Operation(summary = "Which alerts are on, their channel, fee reminder days, quiet hours and the daily limit")
    public ResponseEntity<MessagingDtos.Settings> settings() {
        return ResponseEntity.ok(messaging.settings());
    }

    @PutMapping("/api/v1/messaging/settings")
    @PreAuthorize("hasAuthority('messaging:manage')")
    @Operation(summary = "Change the parent alert settings")
    public ResponseEntity<MessagingDtos.Settings> updateSettings(@Valid @RequestBody MessagingDtos.Settings request) {
        return ResponseEntity.ok(messaging.updateSettings(request));
    }

    @GetMapping("/api/v1/messaging/messages")
    @PreAuthorize("hasAuthority('messaging:manage')")
    @Operation(summary = "The message log, newest first; numbers masked")
    public ResponseEntity<PageResponse<MessagingDtos.Entry>> log(
            @RequestParam(required = false) OutboxStatus status,
            @RequestParam(required = false) ParentAlert alert,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return ResponseEntity.ok(messaging.log(status, alert, from, to, page, size));
    }

    @GetMapping("/api/v1/messaging/summary")
    @PreAuthorize("hasAuthority('messaging:manage')")
    @Operation(summary = "Test mode or not, today's count against the limit, and this month's")
    public ResponseEntity<MessagingDtos.Summary> summary() {
        return ResponseEntity.ok(messaging.summary());
    }

    @PostMapping("/api/v1/messaging/messages/{id}/send-again")
    @PreAuthorize("hasAuthority('messaging:manage')")
    @Operation(summary = "Queue a failed or skipped message again, to the number on file now")
    public ResponseEntity<MessagingDtos.Entry> sendAgain(@PathVariable UUID id) {
        return ResponseEntity.ok(messaging.sendAgain(id));
    }

    @PutMapping("/api/v1/students/{id}/guardians/{guardianId}/alerts")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Record a parent's choices: opted out of alerts, agreed to WhatsApp")
    public ResponseEntity<StudentDetail> guardianAlerts(@PathVariable UUID id, @PathVariable UUID guardianId,
                                                        @RequestBody MessagingDtos.GuardianAlerts request) {
        messaging.setGuardianAlerts(id, guardianId, request);
        return ResponseEntity.ok(students.get(id));
    }
}

package com.schoolmanagement.people.enrollment;

import com.schoolmanagement.people.enrollment.dto.PromotionResult;
import com.schoolmanagement.people.enrollment.dto.PromotionRequest;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.enrollment.dto.EnrollmentResponse;
import com.schoolmanagement.people.enrollment.dto.TransferRequest;
import com.schoolmanagement.people.enrollment.dto.UpdateEnrollmentStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Student placement in sections.
 *
 * <p>Guarded by the student permissions rather than the academics ones:
 * enrolling a child is a student-record action, and the office clerk who
 * admits students is the same person who places them. An administrator who
 * may only manage the timetable has no reason to move children between
 * classes.
 */
@RestController
@RequestMapping("/api/v1/enrollments")
@Tag(name = "Enrolments", description = "Placing students in sections for the current session")
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    public EnrollmentController(EnrollmentService enrollmentService) {
        this.enrollmentService = enrollmentService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Enrol a student into a section for the current session")
    public ResponseEntity<EnrollmentResponse> enrol(@Valid @RequestBody EnrollmentRequest request) {
        EnrollmentResponse created = enrollmentService.enrol(request);
        return ResponseEntity
                .created(URI.create("/api/v1/enrollments/" + created.id()))
                .body(created);
    }

    @PostMapping("/promote")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Promote chosen students of a section into next session's section")
    public ResponseEntity<PromotionResult> promote(@Valid @RequestBody PromotionRequest request) {
        return ResponseEntity.ok(enrollmentService.promote(request));
    }

    @PostMapping("/promote/plan")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Promote a section with one choice per student: move up, keep in class, or passed out")
    public ResponseEntity<com.schoolmanagement.people.enrollment.dto.PromotionPlanResult> promotePlan(
            @Valid @RequestBody com.schoolmanagement.people.enrollment.dto.PromotionPlanRequest request) {
        return ResponseEntity.ok(enrollmentService.promotePlan(request));
    }

    @PostMapping("/{id}/transfer")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Move an enrolment to a different section")
    public ResponseEntity<EnrollmentResponse> transfer(@PathVariable UUID id,
                                                       @Valid @RequestBody TransferRequest request) {
        return ResponseEntity.ok(enrollmentService.transfer(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('student:update')")
    @Operation(summary = "Close out an enrolment: withdrawn, completed or transferred out")
    public ResponseEntity<EnrollmentResponse> changeStatus(
            @PathVariable UUID id, @Valid @RequestBody UpdateEnrollmentStatusRequest request) {
        return ResponseEntity.ok(enrollmentService.changeStatus(id, request));
    }

    @GetMapping("/sections/{sectionId}")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "The register for a section this session")
    public ResponseEntity<List<EnrollmentResponse>> roster(@PathVariable UUID sectionId) {
        return ResponseEntity.ok(enrollmentService.roster(sectionId));
    }

    @GetMapping("/students/{studentId}")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Every session a student has been placed in, newest first")
    public ResponseEntity<List<EnrollmentResponse>> history(@PathVariable UUID studentId) {
        return ResponseEntity.ok(enrollmentService.historyFor(studentId));
    }

    @GetMapping("/students/{studentId}/current")
    @PreAuthorize("hasAuthority('student:read')")
    @Operation(summary = "Where a student sits this session; 404 if not yet enrolled")
    public ResponseEntity<EnrollmentResponse> current(@PathVariable UUID studentId) {
        return ResponseEntity.ok(enrollmentService.currentFor(studentId));
    }
}

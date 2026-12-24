package com.schoolmanagement.portal;

import com.schoolmanagement.attendance.dto.AttendanceSummaryResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.portal.dto.PortalChild;
import com.schoolmanagement.portal.dto.PortalExam;
import com.schoolmanagement.portal.dto.PortalPayment;
import com.schoolmanagement.portal.dto.PortalProfile;
import com.schoolmanagement.timetable.dto.TimetableGridResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A parent's view of their children.
 *
 * <p>Every endpoint needs {@code portal:parent}, which only {@code PARENT}
 * holds; a student's account is refused here with 403 before any child id is
 * looked at. The child id is then resolved through the caller's own links by
 * {@link PortalAccessResolver}, and anything it does not return is a 404.
 */
@RestController
@RequestMapping("/api/v1/portal/children")
@PreAuthorize("hasAuthority('portal:parent')")
@Tag(name = "Portal: parent", description = "A parent's children, each resolved through the parent's own links")
public class ParentPortalController {

    private final PortalService portal;

    public ParentPortalController(PortalService portal) {
        this.portal = portal;
    }

    @GetMapping
    @Operation(summary = "The children this parent may see")
    public ResponseEntity<List<PortalChild>> children() {
        return ResponseEntity.ok(portal.children());
    }

    @GetMapping("/{childId}")
    @Operation(summary = "A child's profile")
    public ResponseEntity<PortalProfile> child(@PathVariable UUID childId) {
        return ResponseEntity.ok(portal.child(childId));
    }

    /** Through the parent's own links: another child, or one without portal access, is not found. */
    @GetMapping("/{childId}/photo")
    @Operation(summary = "A child's photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID childId) {
        return portal.childPhoto(childId)
                .map(photo -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(photo.contentType()))
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .header("X-Content-Type-Options", "nosniff")
                        .body(photo.content()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/{childId}/attendance")
    @Operation(summary = "A child's attendance summary; defaults to this session so far")
    public ResponseEntity<AttendanceSummaryResponse> attendance(
            @PathVariable UUID childId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(portal.childAttendance(childId, from, to));
    }

    @GetMapping("/{childId}/results")
    @Operation(summary = "Published exams a child has a result for")
    public ResponseEntity<List<PortalExam>> results(@PathVariable UUID childId) {
        return ResponseEntity.ok(portal.childResults(childId));
    }

    @GetMapping("/{childId}/progress")
    @Operation(summary = "One child's progress this year: attendance and their own marks subject by subject; no rank, no class average")
    public ResponseEntity<com.schoolmanagement.portal.dto.PortalProgress> progress(@PathVariable UUID childId) {
        return ResponseEntity.ok(portal.childProgress(childId));
    }

    @GetMapping("/{childId}/results/{examId}")
    @Operation(summary = "A child's result in one published exam")
    public ResponseEntity<StudentResultResponse> result(@PathVariable UUID childId, @PathVariable UUID examId) {
        return ResponseEntity.ok(portal.childResult(childId, examId));
    }

    @GetMapping("/{childId}/invoices")
    @PreAuthorize("hasAuthority('portal:parent') and hasAuthority('portal:fees')")
    @Operation(summary = "A child's invoices")
    public ResponseEntity<List<InvoiceSummary>> invoices(@PathVariable UUID childId) {
        return ResponseEntity.ok(portal.childInvoices(childId));
    }

    @GetMapping("/{childId}/payments")
    @PreAuthorize("hasAuthority('portal:parent') and hasAuthority('portal:fees')")
    @Operation(summary = "Payments received for a child")
    public ResponseEntity<List<PortalPayment>> payments(@PathVariable UUID childId) {
        return ResponseEntity.ok(portal.childPayments(childId));
    }

    @GetMapping("/{childId}/timetable")
    @Operation(summary = "A child's section timetable this session")
    public ResponseEntity<TimetableGridResponse> timetable(@PathVariable UUID childId) {
        return ResponseEntity.ok(portal.childTimetable(childId));
    }

    @GetMapping("/{childId}/homework")
    @Operation(summary = "A child's homework: their own section's only, soonest due first")
    public ResponseEntity<List<com.schoolmanagement.homework.dto.HomeworkDtos.HomeworkResponse>> homework(@PathVariable UUID childId) {
        return ResponseEntity.ok(portal.childHomework(childId));
    }

    @GetMapping("/{childId}/homework/files/{fileId}")
    @Operation(summary = "An attachment of a child's homework")
    public ResponseEntity<byte[]> homeworkFile(@PathVariable UUID childId, @PathVariable UUID fileId) {
        return com.schoolmanagement.homework.HomeworkFiles.send(portal.childHomeworkFile(childId, fileId));
    }
}

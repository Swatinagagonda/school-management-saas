package com.schoolmanagement.people.certificate;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.people.certificate.CertificateService.Award;
import com.schoolmanagement.people.certificate.CertificateService.CertificateView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Student certificates (owner, 2026-12-13, V81). */
@RestController
@RequestMapping("/api/v1/certificates")
public class CertificateController {

    public record IssueRequest(List<Award> awards) {
    }

    public record CancelRequest(String reason) {
    }

    private final CertificateService service;
    private final AttendanceAwardService attendanceAwards;
    private final ExamAwardService examAwards;

    public CertificateController(CertificateService service, AttendanceAwardService attendanceAwards,
                                 ExamAwardService examAwards) {
        this.service = service;
        this.attendanceAwards = attendanceAwards;
        this.examAwards = examAwards;
    }

    /**
     * 100% Attendance for a class and period, from the attendance records (step C3): school days, marked days and where
     * each current student stands. Read only; nothing is ticked or issued.
     */
    @GetMapping("/attendance-check")
    @PreAuthorize("hasAuthority('certificate:issue')")
    @Operation(summary = "Who has 100% attendance in a class for a period")
    public AttendanceAwardService.Check attendanceCheck(
            @RequestParam UUID sectionId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return attendanceAwards.check(sectionId, from, to);
    }

    /** The published exams this class sat this school year (step C4). */
    @GetMapping("/exams")
    @PreAuthorize("hasAuthority('certificate:issue')")
    @Operation(summary = "Published exams a class sat this school year")
    public List<ExamAwardService.ExamOption> exams(@RequestParam UUID sectionId) {
        return examAwards.exams(sectionId);
    }

    /** Academic Excellence: first in class on one exam, or several combined by weightage. Read only. */
    @GetMapping("/toppers")
    @PreAuthorize("hasAuthority('certificate:issue')")
    @Operation(summary = "Who is first in class in published results")
    public ExamAwardService.Suggestions toppers(@RequestParam UUID sectionId, @RequestParam List<UUID> examIds) {
        return examAwards.toppers(sectionId, examIds);
    }

    /** Most Improved Student: the biggest rise from one published exam to another. Read only. */
    @GetMapping("/most-improved")
    @PreAuthorize("hasAuthority('certificate:issue')")
    @Operation(summary = "Who improved most between two published exams")
    public ExamAwardService.Suggestions mostImproved(@RequestParam UUID sectionId, @RequestParam UUID firstExamId,
                                                     @RequestParam UUID secondExamId) {
        return examAwards.improvement(sectionId, firstExamId, secondExamId);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('certificate:read')")
    @Operation(summary = "The issue history, newest first: search by name, serial or title, award and dates")
    public PageResponse<CertificateView> history(@RequestParam(required = false) String q,
                                                 @RequestParam(required = false) CertificateKind kind,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                 @RequestParam(defaultValue = "false") boolean withCancelled,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "25") int size) {
        return service.history(q, kind, from, to, withCancelled, page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('certificate:read')")
    @Operation(summary = "One certificate")
    public CertificateView get(@PathVariable UUID id) {
        return service.get(id);
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('certificate:read')")
    @Operation(summary = "One certificate as a PDF, exactly as issued (reprint)")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        return file(service.pdf(List.of(id)));
    }

    @GetMapping("/pdf")
    @PreAuthorize("hasAuthority('certificate:read')")
    @Operation(summary = "Several certificates in one PDF, one page each, in the order given")
    public ResponseEntity<byte[]> pdfs(@RequestParam List<UUID> ids) {
        return file(service.pdf(ids));
    }

    private static ResponseEntity<byte[]> file(CertificateService.CertificateFile file) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(file.fileName()).build().toString())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.pdf());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('certificate:issue')")
    @Operation(summary = "Issue the certificates the office confirmed, all or none, each with its own serial")
    public List<CertificateView> issue(@RequestBody IssueRequest request) {
        return service.issue(request.awards());
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('certificate:issue')")
    @Operation(summary = "Cancel a certificate with a reason; it stays in the history")
    public CertificateView cancel(@PathVariable UUID id, @RequestBody CancelRequest request) {
        return service.cancel(id, request.reason());
    }
}

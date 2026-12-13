package com.schoolmanagement.people.certificate;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.people.certificate.CertificateService.Award;
import com.schoolmanagement.people.certificate.CertificateService.CertificateView;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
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

    public CertificateController(CertificateService service) {
        this.service = service;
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

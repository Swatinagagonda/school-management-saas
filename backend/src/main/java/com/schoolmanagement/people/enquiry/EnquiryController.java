package com.schoolmanagement.people.enquiry;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.people.enquiry.dto.EnquiryCounts;
import com.schoolmanagement.people.enquiry.dto.EnquiryRequest;
import com.schoolmanagement.people.enquiry.dto.EnquiryResponse;
import com.schoolmanagement.people.enquiry.dto.EnquiryStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/**
 * Admission enquiries. Reading needs enquiry:read; recording and following up
 * need enquiry:manage. Admitting from an enquiry is {@code POST /students}
 * with {@code enquiryId}, so it goes through the one admission there is.
 */
@RestController
@RequestMapping("/api/v1/enquiries")
@Tag(name = "Admission enquiries", description = "Families asking about a place, followed up to admission")
public class EnquiryController {

    /** As on the student list: a page is never larger than this. */
    private static final int MAX_PAGE_SIZE = 100;

    private static final Sort NEWEST = Sort.by(Sort.Direction.DESC, "id");
    /** Booked visits first, soonest first (only they have a day; Postgres puts no day last), then newest. */
    private static final Sort OPEN_ORDER = Sort.by(Sort.Order.asc("visitOn"), Sort.Order.asc("visitTime"),
            Sort.Order.desc("id"));

    private final EnquiryService service;

    public EnquiryController(EnquiryService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('enquiry:read')")
    @Operation(summary = "Enquiries, newest first; by status, class, or a name, phone or enquiry number. "
            + "With open=true, only those still being followed up: booked visits first, soonest first, then newest")
    public ResponseEntity<PageResponse<EnquiryResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) EnquiryStatus status,
            @RequestParam(required = false) UUID classId,
            @RequestParam(defaultValue = "false") boolean open,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), open ? OPEN_ORDER : NEWEST);
        return ResponseEntity.ok(service.list(search, status, classId, open, pageable));
    }

    @GetMapping("/counts")
    @PreAuthorize("hasAuthority('enquiry:read')")
    @Operation(summary = "How many enquiries are in each status, and how many are open")
    public ResponseEntity<EnquiryCounts> counts() {
        return ResponseEntity.ok(service.counts());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('enquiry:read')")
    @Operation(summary = "One enquiry")
    public ResponseEntity<EnquiryResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('enquiry:manage')")
    @Operation(summary = "Record an enquiry; its number is given by the server")
    public ResponseEntity<EnquiryResponse> create(@Valid @RequestBody EnquiryRequest request) {
        EnquiryResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/enquiries/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('enquiry:manage')")
    @Operation(summary = "Correct an enquiry's details")
    public ResponseEntity<EnquiryResponse> update(@PathVariable UUID id, @Valid @RequestBody EnquiryRequest request) {
        return ResponseEntity.ok(service.update(id, request));
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAuthority('enquiry:manage')")
    @Operation(summary = "Move an enquiry on: Contacted, Visit booked (with a day), Closed (with a reason), or reopened")
    public ResponseEntity<EnquiryResponse> changeStatus(@PathVariable UUID id,
                                                        @Valid @RequestBody EnquiryStatusRequest request) {
        return ResponseEntity.ok(service.changeStatus(id, request));
    }
}

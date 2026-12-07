package com.schoolmanagement.leave;

import com.schoolmanagement.leave.dto.AskLeaveRequest;
import com.schoolmanagement.leave.dto.LeaveDecisionRequest;
import com.schoolmanagement.leave.dto.LeaveDetail;
import com.schoolmanagement.leave.dto.LeavePreview;
import com.schoolmanagement.leave.dto.LeavePreviewRequest;
import com.schoolmanagement.leave.dto.LeaveSummary;
import com.schoolmanagement.leave.dto.MyLeave;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Staff leave. Asking for and calling off your own needs leave:request;
 * deciding needs leave:approve. Nobody decides on their own.
 *
 * <p>The principal has no "My leave" (owner, 2026-12-07): the Principal role
 * keeps leave:request (no migration) but is refused asking, previewing,
 * listing or calling off their own leave here.
 */
@RestController
@RequestMapping("/api/v1/leave")
@Tag(name = "Leave", description = "Staff asking for leave, and the principal deciding")
public class LeaveController {

    /** Your own leave: leave:request, and not the principal (owner, 2026-12-07). */
    static final String OWN_LEAVE = "hasAuthority('leave:request') and !hasRole('PRINCIPAL')";

    private final LeaveService service;

    public LeaveController(LeaveService service) {
        this.service = service;
    }

    @GetMapping("/mine")
    @PreAuthorize(OWN_LEAVE)
    @Operation(summary = "Your own leave requests, and the days taken this year")
    public ResponseEntity<MyLeave> mine() {
        return ResponseEntity.ok(service.mine());
    }

    @PostMapping("/preview")
    @PreAuthorize(OWN_LEAVE)
    @Operation(summary = "The working days some dates would be, without asking")
    public ResponseEntity<LeavePreview> preview(@Valid @RequestBody LeavePreviewRequest request) {
        return ResponseEntity.ok(service.preview(request));
    }

    @PostMapping
    @PreAuthorize(OWN_LEAVE)
    @Operation(summary = "Ask for your own leave")
    public ResponseEntity<LeaveDetail> ask(@Valid @RequestBody AskLeaveRequest request) {
        return ResponseEntity.ok(service.ask(request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(OWN_LEAVE)
    @Operation(summary = "Withdraw your request, or call off approved leave not yet taken")
    public ResponseEntity<LeaveDetail> cancel(@PathVariable UUID id) {
        return ResponseEntity.ok(service.cancel(id));
    }

    @GetMapping("/requests")
    @PreAuthorize("hasAuthority('leave:approve')")
    @Operation(summary = "Staff leave requests of a status, waiting ones by default; without reasons")
    public ResponseEntity<List<LeaveSummary>> list(@RequestParam(required = false) LeaveStatus status) {
        return ResponseEntity.ok(service.list(status));
    }

    @GetMapping("/requests/{id}")
    @PreAuthorize("hasAnyAuthority('leave:approve', 'leave:request')")
    @Operation(summary = "A request with its reason: for whoever decides, or the person who asked")
    public ResponseEntity<LeaveDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping("/requests/{id}/approve")
    @PreAuthorize("hasAuthority('leave:approve')")
    @Operation(summary = "Approve, marking each working day Leave in staff attendance")
    public ResponseEntity<LeaveDetail> approve(@PathVariable UUID id) {
        return ResponseEntity.ok(service.approve(id));
    }

    @PostMapping("/requests/{id}/reject")
    @PreAuthorize("hasAuthority('leave:approve')")
    @Operation(summary = "Reject, with a short reason the person who asked will see")
    public ResponseEntity<LeaveDetail> reject(@PathVariable UUID id, @Valid @RequestBody LeaveDecisionRequest request) {
        return ResponseEntity.ok(service.reject(id, request.reason()));
    }
}

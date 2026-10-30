package com.schoolmanagement.leave;

import com.schoolmanagement.leave.dto.AskLeaveRequest;
import com.schoolmanagement.leave.dto.LeaveDetail;
import com.schoolmanagement.leave.dto.LeavePreview;
import com.schoolmanagement.leave.dto.LeavePreviewRequest;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * A parent asking for their child's leave, in the portal. Only a child this
 * parent may see; anyone else's is "not found", as everywhere in the portal.
 */
@RestController
@RequestMapping("/api/v1/portal/children/{childId}/leave")
@Tag(name = "Portal: leave", description = "A parent asks for their child's leave")
@PreAuthorize("hasAuthority('portal:parent')")
public class PortalLeaveController {

    private final StudentLeaveService service;

    public PortalLeaveController(StudentLeaveService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "This child's leave requests, newest first")
    public ResponseEntity<List<LeaveDetail>> list(@PathVariable UUID childId) {
        return ResponseEntity.ok(service.forChild(childId));
    }

    @PostMapping("/preview")
    @Operation(summary = "The school days some dates would be, without asking")
    public ResponseEntity<LeavePreview> preview(@PathVariable UUID childId, @Valid @RequestBody LeavePreviewRequest request) {
        return ResponseEntity.ok(service.preview(childId, request));
    }

    @PostMapping
    @Operation(summary = "Ask for leave for this child; the class teacher decides")
    public ResponseEntity<LeaveDetail> ask(@PathVariable UUID childId, @Valid @RequestBody AskLeaveRequest request) {
        return ResponseEntity.ok(service.ask(childId, request));
    }

    @PostMapping("/{leaveId}/cancel")
    @Operation(summary = "Withdraw a request, or call off approved leave not yet taken")
    public ResponseEntity<LeaveDetail> cancel(@PathVariable UUID childId, @PathVariable UUID leaveId) {
        return ResponseEntity.ok(service.cancel(childId, leaveId));
    }
}

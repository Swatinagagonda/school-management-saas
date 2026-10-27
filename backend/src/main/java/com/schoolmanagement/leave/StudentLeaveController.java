package com.schoolmanagement.leave;

import com.schoolmanagement.leave.dto.LeaveDecisionRequest;
import com.schoolmanagement.leave.dto.LeaveDetail;
import com.schoolmanagement.leave.dto.StudentLeaveBoard;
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

import java.util.UUID;

/**
 * Student leave, for whoever decides: a class teacher (attendance:mark, and
 * the class teacher of the child's class) or, while they are away, the
 * principal (leave:approve). The service decides which requests are theirs.
 */
@RestController
@RequestMapping("/api/v1/leave/students")
@Tag(name = "Student leave", description = "Leave a parent asked for, decided by the class teacher")
@PreAuthorize("hasAnyAuthority('attendance:mark', 'leave:approve')")
public class StudentLeaveController {

    private final StudentLeaveService service;

    public StudentLeaveController(StudentLeaveService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The requests you decide, waiting ones by default, and the classes you teach; without reasons")
    public ResponseEntity<StudentLeaveBoard> board(@RequestParam(required = false) LeaveStatus status) {
        return ResponseEntity.ok(service.board(status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "A request with its reason")
    public ResponseEntity<LeaveDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.get(id));
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve: days already taken become Excused, later ones show Excused on the register")
    public ResponseEntity<LeaveDetail> approve(@PathVariable UUID id) {
        return ResponseEntity.ok(service.approve(id));
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject, with a short reason the parent will see")
    public ResponseEntity<LeaveDetail> reject(@PathVariable UUID id, @Valid @RequestBody LeaveDecisionRequest request) {
        return ResponseEntity.ok(service.reject(id, request.reason()));
    }
}

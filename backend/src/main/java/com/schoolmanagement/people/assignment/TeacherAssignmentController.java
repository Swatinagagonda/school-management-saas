package com.schoolmanagement.people.assignment;

import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Teacher-to-subject assignments.
 *
 * <p>Creating one grants a teacher access to a register in Phase 9, so writing
 * is gated on {@code academics:manage} -- the permission V3 gives to
 * administrators and withholds from teachers. A teacher who could assign
 * themselves a section would have granted themselves access to it.
 */
@RestController
@RequestMapping("/api/v1/teacher-assignments")
@Tag(name = "Teacher assignments", description = "Who teaches which subject in which section")
public class TeacherAssignmentController {

    private final TeacherAssignmentService assignmentService;

    public TeacherAssignmentController(TeacherAssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Assign a teacher to a subject in a section for the current session")
    public ResponseEntity<TeacherAssignmentResponse> assign(
            @Valid @RequestBody TeacherAssignmentRequest request) {

        TeacherAssignmentResponse created = assignmentService.assign(request);
        return ResponseEntity
                .created(URI.create("/api/v1/teacher-assignments/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Remove an assignment, revoking that teacher's access to the register")
    public ResponseEntity<Void> unassign(@PathVariable UUID id) {
        assignmentService.unassign(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sections/{sectionId}")
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "Everything taught in one section this session")
    public ResponseEntity<List<TeacherAssignmentResponse>> forSection(@PathVariable UUID sectionId) {
        return ResponseEntity.ok(assignmentService.forSection(sectionId));
    }

    @GetMapping("/teachers/{staffId}")
    @PreAuthorize("hasAuthority('staff:read')")
    @Operation(summary = "One teacher's workload this session")
    public ResponseEntity<List<TeacherAssignmentResponse>> forTeacher(@PathVariable UUID staffId) {
        return ResponseEntity.ok(assignmentService.forTeacher(staffId));
    }
}

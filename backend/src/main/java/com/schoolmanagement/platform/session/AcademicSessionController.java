package com.schoolmanagement.platform.session;

import com.schoolmanagement.platform.session.dto.AcademicSessionRequest;
import com.schoolmanagement.platform.session.dto.AcademicSessionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/** Academic years of the caller's school. Tenant-scoped like every other module. */
@RestController
@RequestMapping("/api/v1/academics/sessions")
@Tag(name = "Academic sessions", description = "Academic years")
public class AcademicSessionController {

    private final AcademicSessionService sessionService;

    public AcademicSessionController(AcademicSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "List academic sessions, newest first")
    public ResponseEntity<List<AcademicSessionResponse>> list() {
        return ResponseEntity.ok(sessionService.list());
    }

    @GetMapping("/current")
    @PreAuthorize("hasAuthority('academics:read')")
    @Operation(summary = "The session currently in effect")
    public ResponseEntity<AcademicSessionResponse> current() {
        return ResponseEntity.ok(sessionService.getCurrent());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Create an academic session")
    public ResponseEntity<AcademicSessionResponse> create(
            @Valid @RequestBody AcademicSessionRequest request) {
        AcademicSessionResponse created = sessionService.create(request);
        return ResponseEntity
                .created(URI.create("/api/v1/academics/sessions/" + created.id()))
                .body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Update an academic session")
    public ResponseEntity<AcademicSessionResponse> update(
            @PathVariable UUID id, @Valid @RequestBody AcademicSessionRequest request) {
        return ResponseEntity.ok(sessionService.update(id, request));
    }

    @PostMapping("/{id}/set-current")
    @PreAuthorize("hasAuthority('academics:manage')")
    @Operation(summary = "Make this the current session")
    public ResponseEntity<AcademicSessionResponse> setCurrent(@PathVariable UUID id) {
        return ResponseEntity.ok(sessionService.setCurrent(id));
    }
}

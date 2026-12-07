package com.schoolmanagement.leave;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * "Principal away" (owner, 2026-12-07): read by the school's staff (a quiet line on their dashboard), changed by the
 * principal or an admin who approves leave.
 */
@RestController
@RequestMapping("/api/v1/leave/principal-away")
@Tag(name = "Principal away", description = "While the principal is away, the office decides leave")
public class PrincipalAwayController {

    public record AwayRequest(@NotNull(message = "Choose the date the principal is away until") LocalDate until) {
    }

    private final PrincipalAway away;

    public PrincipalAwayController(PrincipalAway away) {
        this.away = away;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('leave:request', 'leave:approve', 'attendance:mark')")
    @Operation(summary = "Whether the principal is away, and until when")
    public ResponseEntity<PrincipalAway.Status> status() {
        return ResponseEntity.ok(away.status());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('leave:approve')")
    @Operation(summary = "Mark the principal away from today until a date")
    public ResponseEntity<PrincipalAway.Status> markAway(@Valid @RequestBody AwayRequest request) {
        return ResponseEntity.ok(away.markAway(request.until()));
    }

    @DeleteMapping
    @PreAuthorize("hasAuthority('leave:approve')")
    @Operation(summary = "The principal is back: they decide leave again from today")
    public ResponseEntity<PrincipalAway.Status> back() {
        return ResponseEntity.ok(away.back());
    }
}

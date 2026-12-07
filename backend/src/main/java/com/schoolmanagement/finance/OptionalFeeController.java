package com.schoolmanagement.finance;

import com.schoolmanagement.finance.dto.OptionalFeeTakers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Optional fees (owner, 2026-12-07): who takes transport, a trip or a club this school year. Seen by whoever sees
 * fees; changed under Fee setup.
 */
@RestController
@RequestMapping("/api/v1/fees/optional")
@Tag(name = "Optional fees", description = "Which students take an optional fee, such as transport")
public class OptionalFeeController {

    /** The students to add, at most a few classes at a time. */
    public record AddTakers(@NotEmpty(message = "Choose at least one student") @Size(max = 500) List<UUID> studentIds) {
    }

    private final OptionalFeeService service;

    public OptionalFeeController(OptionalFeeService service) {
        this.service = service;
    }

    @GetMapping("/counts")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "How many students take each optional fee this school year")
    public ResponseEntity<Map<UUID, Long>> counts() {
        return ResponseEntity.ok(service.counts());
    }

    @GetMapping("/{headId}")
    @PreAuthorize("hasAuthority('invoice:read')")
    @Operation(summary = "The students taking one optional fee this school year")
    public ResponseEntity<OptionalFeeTakers> takers(@PathVariable UUID headId) {
        return ResponseEntity.ok(service.takers(headId));
    }

    @PostMapping("/{headId}/students")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Add students to an optional fee; those already taking it are left as they are")
    public ResponseEntity<Map<String, Integer>> add(@PathVariable UUID headId, @Valid @RequestBody AddTakers request) {
        return ResponseEntity.ok(Map.of("added", service.add(headId, request.studentIds())));
    }

    @DeleteMapping("/{headId}/students/{studentId}")
    @PreAuthorize("hasAuthority('fee:manage')")
    @Operation(summary = "Take a student off an optional fee; bills already made keep it")
    public ResponseEntity<Void> remove(@PathVariable UUID headId, @PathVariable UUID studentId) {
        service.remove(headId, studentId);
        return ResponseEntity.noContent().build();
    }
}

package com.schoolmanagement.platform.campus;

import com.schoolmanagement.platform.campus.dto.CampusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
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

/**
 * Campuses of the caller's school.
 *
 * <p>Note what is absent: no school id parameter anywhere, and no ownership
 * check in any method. The tenant comes from the verified token, Hibernate
 * filters every query by it, and a PostgreSQL policy enforces the same rule
 * independently. A campus belonging to another school is not "forbidden" --
 * it is not visible, so a foreign id returns 404 rather than 403. A 403 would
 * confirm the record exists.
 */
@RestController
@RequestMapping("/api/v1/campuses")
@Tag(name = "Campuses", description = "Campuses of the authenticated user's school")
public class CampusController {

    private final CampusService campusService;

    public CampusController(CampusService campusService) {
        this.campusService = campusService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('school:read')")
    @Operation(summary = "List the campuses of your school")
    public ResponseEntity<List<CampusResponse>> list() {
        return ResponseEntity.ok(campusService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('school:read')")
    @Operation(summary = "Fetch one campus of your school")
    public ResponseEntity<CampusResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(campusService.get(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Add a campus")
    public ResponseEntity<CampusResponse> create(@Valid @RequestBody CampusRequest request) {
        CampusResponse created = campusService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/campuses/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Update a campus")
    public ResponseEntity<CampusResponse> update(@PathVariable UUID id,
                                                 @Valid @RequestBody CampusRequest request) {
        return ResponseEntity.ok(campusService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('school:configure')")
    @Operation(summary = "Deactivate a campus (never a hard delete)")
    public ResponseEntity<Void> deactivate(@PathVariable UUID id) {
        campusService.deactivate(id);
        return ResponseEntity.noContent().build();
    }
}

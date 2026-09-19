package com.schoolmanagement.platform.campus;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Campuses of the caller's school.
 *
 * <p>Note what is absent: no school id parameter anywhere, and no ownership
 * check in any method. The tenant comes from the verified token, Hibernate
 * filters every query by it, and a PostgreSQL policy enforces the same rule
 * independently. A campus belonging to another school is not "forbidden" --
 * it is simply not visible, so the lookup below returns 404 rather than 403.
 * A 403 would confirm the record exists.
 */
@RestController
@RequestMapping("/api/v1/campuses")
@Tag(name = "Campuses", description = "Campuses of the authenticated user's school")
public class CampusController {

    private final CampusRepository campusRepository;

    public CampusController(CampusRepository campusRepository) {
        this.campusRepository = campusRepository;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('school:read')")
    @Transactional(readOnly = true)
    @Operation(summary = "List the campuses of your school")
    public ResponseEntity<List<CampusResponse>> list() {
        return ResponseEntity.ok(
                campusRepository.findAllByActiveTrueOrderByNameAsc()
                        .stream().map(CampusResponse::from).toList());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('school:read')")
    @Transactional(readOnly = true)
    @Operation(summary = "Fetch one campus of your school")
    public ResponseEntity<CampusResponse> get(@PathVariable UUID id) {
        return campusRepository.findByUuid(id)
                .map(CampusResponse::from)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> ResourceNotFoundException.of("Campus", id));
    }
}

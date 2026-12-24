package com.schoolmanagement.transport;

import com.schoolmanagement.transport.ParentBusService.ChildBus;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * A parent's live view of their own child's bus (owner, 2026-12-24, step T3). portal:parent only: a student's
 * account is refused before any child is looked at; the child is then found only through the parent's own links.
 */
@RestController
@PreAuthorize("hasAuthority('portal:parent')")
public class ParentBusController {

    private final ParentBusService service;

    public ParentBusController(ParentBusService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/portal/children/{childId}/bus")
    @Operation(summary = "Your child's bus: route, stop, and while a trip runs, where the bus is and when it reaches the stop")
    public ResponseEntity<ChildBus> bus(@PathVariable UUID childId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.bus(childId));
    }
}

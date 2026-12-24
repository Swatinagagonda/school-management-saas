package com.schoolmanagement.transport;

import com.schoolmanagement.transport.TransportLiveService.LiveBus;
import com.schoolmanagement.transport.TransportLiveService.TripDetail;
import com.schoolmanagement.transport.TransportLiveService.TripRow;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Bus tracking, step T5: the office's live view, trips and replay, behind transport:manage (owner, 2026-12-24). */
@RestController
@RequestMapping("/api/v1/transport")
@PreAuthorize("hasAuthority('transport:manage')")
public class TransportLiveController {

    private final TransportLiveService service;

    public TransportLiveController(TransportLiveService service) {
        this.service = service;
    }

    @GetMapping("/live")
    @Operation(summary = "Every running bus: where it is, its next stop, its children, and any warning (late, not moving, no signal)")
    public ResponseEntity<List<LiveBus>> live() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.live());
    }

    @GetMapping("/trips")
    @Operation(summary = "Trips between two days (the last 90 by default), newest first; by bus or route")
    public List<TripRow> trips(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                               @RequestParam(required = false) UUID busId,
                               @RequestParam(required = false) UUID routeId) {
        return service.trips(from, to, busId, routeId);
    }

    @GetMapping("/trips/{id}")
    @Operation(summary = "One trip: stops reached and when, children ticked, and its path while the points are kept (30 days)")
    public TripDetail trip(@PathVariable UUID id) {
        return service.trip(id);
    }
}

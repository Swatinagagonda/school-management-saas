package com.schoolmanagement.transport;

import com.schoolmanagement.transport.DriveService.Home;
import com.schoolmanagement.transport.DriveService.PointsRequest;
import com.schoolmanagement.transport.DriveService.StartRequest;
import com.schoolmanagement.transport.DriveService.TickRequest;
import com.schoolmanagement.transport.DriveService.TripView;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** The driver's own trip screen, step T2, behind transport:drive (owner, 2026-12-24). */
@RestController
@RequestMapping("/api/v1/drive")
@PreAuthorize("hasAuthority('transport:drive')")
public class DriveController {

    private final DriveService service;

    public DriveController(DriveService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The driver's buses and routes, the notice, and any trip still running")
    public Home home() {
        return service.home();
    }

    @PostMapping("/notice")
    @Operation(summary = "Agree to the notice about sending the bus's location during trips")
    public Home agree() {
        return service.agree();
    }

    @PostMapping("/trips")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Start a morning or evening trip on one of the driver's routes")
    public TripView start(@Valid @RequestBody StartRequest request) {
        return service.start(request);
    }

    @GetMapping("/trips/{id}")
    @Operation(summary = "One of the driver's trips: stops in order, children at each stop, the next stop")
    public TripView trip(@PathVariable UUID id) {
        return service.trip(id);
    }

    @PostMapping("/trips/{id}/locations")
    @Operation(summary = "The bus's locations since the last send, while the trip runs")
    public TripView locations(@PathVariable UUID id, @Valid @RequestBody PointsRequest request) {
        return service.locations(id, request);
    }

    @PutMapping("/trips/{id}/children/{studentId}")
    @Operation(summary = "Tick a child boarded or dropped, or untick")
    public TripView tick(@PathVariable UUID id, @PathVariable UUID studentId, @RequestBody TickRequest request) {
        return service.tick(id, studentId, request);
    }

    @PostMapping("/trips/{id}/end")
    @Operation(summary = "End the trip")
    public TripView end(@PathVariable UUID id) {
        return service.end(id);
    }
}

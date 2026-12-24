package com.schoolmanagement.transport;

import com.schoolmanagement.transport.TransportService.AssignRequest;
import com.schoolmanagement.transport.TransportService.BusRequest;
import com.schoolmanagement.transport.TransportService.BusView;
import com.schoolmanagement.transport.TransportService.RouteRequest;
import com.schoolmanagement.transport.TransportService.RouteView;
import com.schoolmanagement.transport.TransportService.StopsRequest;
import com.schoolmanagement.transport.TransportService.StudentRow;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Bus tracking, step T1: buses, routes, stops and children's stops, behind transport:manage (owner, 2026-12-24). */
@RestController
@RequestMapping("/api/v1/transport")
@PreAuthorize("hasAuthority('transport:manage')")
public class TransportController {

    private final TransportService service;

    public TransportController(TransportService service) {
        this.service = service;
    }

    @GetMapping("/buses")
    @Operation(summary = "The school's buses")
    public List<BusView> buses() {
        return service.buses();
    }

    @PostMapping("/buses")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a bus")
    public BusView addBus(@Valid @RequestBody BusRequest request) {
        return service.addBus(request);
    }

    @PutMapping("/buses/{id}")
    @Operation(summary = "Change a bus (with the version seen)")
    public BusView updateBus(@PathVariable UUID id, @Valid @RequestBody BusRequest request) {
        return service.updateBus(id, request);
    }

    @DeleteMapping("/buses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a bus that runs no route (with the version seen)")
    public void deleteBus(@PathVariable UUID id, @RequestParam Long version) {
        service.deleteBus(id, version);
    }

    @GetMapping("/routes")
    @Operation(summary = "The routes, each with its stops in order")
    public List<RouteView> routes() {
        return service.routes();
    }

    @GetMapping("/routes/{id}")
    @Operation(summary = "One route with its stops")
    public RouteView route(@PathVariable UUID id) {
        return service.route(id);
    }

    @PostMapping("/routes")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a route")
    public RouteView addRoute(@Valid @RequestBody RouteRequest request) {
        return service.addRoute(request);
    }

    @PutMapping("/routes/{id}")
    @Operation(summary = "Change a route (with the version seen)")
    public RouteView updateRoute(@PathVariable UUID id, @Valid @RequestBody RouteRequest request) {
        return service.updateRoute(id, request);
    }

    @DeleteMapping("/routes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a route no child uses (with the version seen)")
    public void deleteRoute(@PathVariable UUID id, @RequestParam Long version) {
        service.deleteRoute(id, version);
    }

    @PutMapping("/routes/{id}/stops")
    @Operation(summary = "Save a route's stops in order, all at once (with the route's version seen)")
    public RouteView saveStops(@PathVariable UUID id, @Valid @RequestBody StopsRequest request) {
        return service.saveStops(id, request);
    }

    @GetMapping("/students")
    @Operation(summary = "The children of one class, or of every class when none is given, with their route and stop")
    public List<StudentRow> students(@RequestParam(required = false) UUID sectionId) {
        return service.students(sectionId);
    }

    @PutMapping("/students/{studentId}")
    @Operation(summary = "Set the route and stop a child uses")
    public StudentRow assign(@PathVariable UUID studentId, @Valid @RequestBody AssignRequest request) {
        return service.assign(studentId, request);
    }

    @DeleteMapping("/students/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "The child no longer uses the bus")
    public void unassign(@PathVariable UUID studentId) {
        service.unassign(studentId);
    }
}

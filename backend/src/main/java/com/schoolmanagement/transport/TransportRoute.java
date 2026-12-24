package com.schoolmanagement.transport;

import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalTime;
import java.util.UUID;

/** A bus route (owner, 2026-12-24, V91): its name, its bus, and when it starts in the morning and the evening. */
@Entity
@Table(name = "transport_routes")
public class TransportRoute extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bus_id")
    private Bus bus;

    @Column(name = "morning_start")
    private LocalTime morningStart;

    @Column(name = "evening_start")
    private LocalTime eveningStart;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    public void describe(String name, Bus bus, LocalTime morningStart, LocalTime eveningStart, boolean active) {
        this.name = name;
        this.bus = bus;
        this.morningStart = morningStart;
        this.eveningStart = eveningStart;
        this.active = active;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Campus getCampus() {
        return campus;
    }

    public String getName() {
        return name;
    }

    public Bus getBus() {
        return bus;
    }

    public LocalTime getMorningStart() {
        return morningStart;
    }

    public LocalTime getEveningStart() {
        return eveningStart;
    }

    public boolean isActive() {
        return active;
    }
}

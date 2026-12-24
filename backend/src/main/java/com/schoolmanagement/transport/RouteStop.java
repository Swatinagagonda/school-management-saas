package com.schoolmanagement.transport;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.UUID;

/**
 * One stop on a route (owner, 2026-12-24, V91): its place in the order, a name and a pin on the map, with its own
 * morning and evening times. Families only ever see the stop's name, never a child's home address (DPDP).
 */
@Entity
@Table(name = "transport_stops")
public class RouteStop extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false, updatable = false)
    private TransportRoute route;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "position", nullable = false)
    private Integer position;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "morning_time")
    private LocalTime morningTime;

    @Column(name = "evening_time")
    private LocalTime eveningTime;

    protected RouteStop() {
    }

    public RouteStop(TransportRoute route) {
        this.route = route;
    }

    public void describe(int position, String name, BigDecimal latitude, BigDecimal longitude, LocalTime morningTime,
                         LocalTime eveningTime) {
        this.position = position;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.morningTime = morningTime;
        this.eveningTime = eveningTime;
    }

    public UUID getUuid() {
        return uuid;
    }

    public TransportRoute getRoute() {
        return route;
    }

    public int getPosition() {
        return position;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public LocalTime getMorningTime() {
        return morningTime;
    }

    public LocalTime getEveningTime() {
        return eveningTime;
    }
}

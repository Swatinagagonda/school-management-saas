package com.schoolmanagement.transport;

import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/** One of the school's buses (owner, 2026-12-24, V91): its number, seats, driver and attendant. */
@Entity
@Table(name = "transport_buses")
public class Bus extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "bus_number", nullable = false, length = 20)
    private String busNumber;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "seats", nullable = false)
    private Integer seats;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "driver_id")
    private Staff driver;

    @Column(name = "attendant_name", length = 120)
    private String attendantName;

    @Column(name = "attendant_phone", length = 30)
    private String attendantPhone;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    public void describe(String busNumber, int seats, Staff driver, String attendantName, String attendantPhone, boolean active) {
        this.busNumber = busNumber;
        this.seats = seats;
        this.driver = driver;
        this.attendantName = attendantName;
        this.attendantPhone = attendantPhone;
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

    public String getBusNumber() {
        return busNumber;
    }

    public int getSeats() {
        return seats;
    }

    public Staff getDriver() {
        return driver;
    }

    public String getAttendantName() {
        return attendantName;
    }

    public String getAttendantPhone() {
        return attendantPhone;
    }

    public boolean isActive() {
        return active;
    }
}

package com.schoolmanagement.attendance;

import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A day the school is closed (ATT-5).
 *
 * <p>A null campus means the whole school. That lets a multi-campus customer
 * close one campus for a local event without declaring a holiday everywhere,
 * which is a real scenario the alternative (a boolean "school wide" flag plus
 * a campus column) models less clearly.
 */
@Entity
@Table(name = "holidays")
public class Holiday extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    /** Null means every campus. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "holiday_date", nullable = false)
    private LocalDate holidayDate;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "holiday_type", nullable = false, length = 20)
    private HolidayType holidayType = HolidayType.PUBLIC;

    protected Holiday() {
        // Required by JPA.
    }

    public Holiday(LocalDate holidayDate, String name, HolidayType holidayType) {
        this.holidayDate = holidayDate;
        this.name = name;
        this.holidayType = holidayType;
    }

    public boolean appliesToWholeSchool() {
        return campus == null;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Campus getCampus() {
        return campus;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
    }

    public LocalDate getHolidayDate() {
        return holidayDate;
    }

    public void setHolidayDate(LocalDate holidayDate) {
        this.holidayDate = holidayDate;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public HolidayType getHolidayType() {
        return holidayType;
    }

    public void setHolidayType(HolidayType holidayType) {
        this.holidayType = holidayType;
    }
}

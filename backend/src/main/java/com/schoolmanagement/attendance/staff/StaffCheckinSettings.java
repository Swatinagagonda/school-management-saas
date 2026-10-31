package com.schoolmanagement.attendance.staff;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * When "late" starts, and where a scan must come from.
 *
 * <p>At most one row per school; a school without one uses the defaults
 * (late after 09:15, no location or network check).
 */
@Entity
@Table(name = "staff_checkin_settings")
public class StaffCheckinSettings extends TenantAware {

    public static final LocalTime DEFAULT_LATE_AFTER = LocalTime.of(9, 15);

    @Column(name = "late_after", nullable = false)
    private LocalTime lateAfter = DEFAULT_LATE_AFTER;

    @Column(name = "require_location", nullable = false)
    private boolean requireLocation;

    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "radius_meters", nullable = false)
    private int radiusMeters = 200;

    @Column(name = "require_network", nullable = false)
    private boolean requireNetwork;

    @Column(name = "allowed_networks", length = 500)
    private String allowedNetworks;

    /** Only the new ID cards check in; the old printed check-in cards are refused (V42). */
    @Column(name = "new_cards_only", nullable = false)
    private boolean newCardsOnly;

    public boolean isNewCardsOnly() {
        return newCardsOnly;
    }

    public void setNewCardsOnly(boolean newCardsOnly) {
        this.newCardsOnly = newCardsOnly;
    }

    public LocalTime getLateAfter() {
        return lateAfter;
    }

    public void setLateAfter(LocalTime lateAfter) {
        this.lateAfter = lateAfter;
    }

    public boolean isRequireLocation() {
        return requireLocation;
    }

    public void setRequireLocation(boolean requireLocation) {
        this.requireLocation = requireLocation;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public void setLatitude(BigDecimal latitude) {
        this.latitude = latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public void setLongitude(BigDecimal longitude) {
        this.longitude = longitude;
    }

    public int getRadiusMeters() {
        return radiusMeters;
    }

    public void setRadiusMeters(int radiusMeters) {
        this.radiusMeters = radiusMeters;
    }

    public boolean isRequireNetwork() {
        return requireNetwork;
    }

    public void setRequireNetwork(boolean requireNetwork) {
        this.requireNetwork = requireNetwork;
    }

    public String getAllowedNetworks() {
        return allowedNetworks;
    }

    public void setAllowedNetworks(String allowedNetworks) {
        this.allowedNetworks = allowedNetworks;
    }
}

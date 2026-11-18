package com.schoolmanagement.platform.plan;

import com.schoolmanagement.common.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * A subscription tier we sell.
 *
 * <p>Platform-owned reference data, not tenant data: plans are shared by every
 * school, so this table gets no {@code school_id} and no row-level security
 * policy.
 *
 * <p>{@code maxStudents} and {@code maxCampuses} are the limits enforced when a
 * school adds records. They are billing primitives, which is why the counts
 * they are checked against must stay cheap to compute.
 */
@Entity
@Table(name = "plans")
public class Plan extends BaseEntity {

    @Column(name = "code", nullable = false, length = 30, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    /**
     * Price in minor currency units (paisa, cents).
     *
     * <p>A {@code long} of minor units, never a {@code double} of major units:
     * 0.1 cannot be represented exactly in binary floating point, so repeated
     * arithmetic drifts. Integers do not drift.
     */
    @Column(name = "price_minor", nullable = false)
    private long priceMinor;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    /** {@code null} means unlimited. */
    @Column(name = "max_students")
    private Integer maxStudents;

    @Column(name = "max_campuses", nullable = false)
    private int maxCampuses;

    /** Active staff allowed; null means no limit (V53, owner 2026-11-07). */
    @Column(name = "max_staff")
    private Integer maxStaff;

    /** The switched-on features, by {@link PlanFeature} name (V53). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "features", nullable = false, columnDefinition = "jsonb")
    private List<String> features = new ArrayList<>();

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    protected Plan() {
        // Required by JPA.
    }

    public Plan(String code, String name, long priceMinor, String currency,
                Integer maxStudents, int maxCampuses, int displayOrder) {
        this.code = code;
        this.name = name;
        this.priceMinor = priceMinor;
        this.currency = currency;
        this.maxStudents = maxStudents;
        this.maxCampuses = maxCampuses;
        this.displayOrder = displayOrder;
    }

    /** True when this plan places no cap on student count. */
    public boolean hasUnlimitedStudents() {
        return maxStudents == null;
    }

    /**
     * Whether a school on this plan may hold the given number of students.
     *
     * <p>Lives on the entity rather than in a service because it is a property
     * of the plan itself, not a workflow.
     */
    public boolean allowsStudentCount(long studentCount) {
        return hasUnlimitedStudents() || studentCount <= maxStudents;
    }

    public boolean allowsCampusCount(long campusCount) {
        return campusCount <= maxCampuses;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getPriceMinor() {
        return priceMinor;
    }

    public void setPriceMinor(long priceMinor) {
        this.priceMinor = priceMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public Integer getMaxStudents() {
        return maxStudents;
    }

    public void setMaxStudents(Integer maxStudents) {
        this.maxStudents = maxStudents;
    }

    public int getMaxCampuses() {
        return maxCampuses;
    }

    public void setMaxCampuses(int maxCampuses) {
        this.maxCampuses = maxCampuses;
    }

    public Integer getMaxStaff() {
        return maxStaff;
    }

    public void setMaxStaff(Integer maxStaff) {
        this.maxStaff = maxStaff;
    }

    /** Whether one more active staff member fits: {@code count} is the total after adding. */
    public boolean allowsStaffCount(long count) {
        return maxStaff == null || count <= maxStaff;
    }

    public boolean hasFeature(PlanFeature feature) {
        return features != null && features.contains(feature.name());
    }

    /** The switched-on features; names no longer known are left out. */
    public Set<PlanFeature> getFeatures() {
        Set<PlanFeature> out = EnumSet.noneOf(PlanFeature.class);
        for (PlanFeature f : PlanFeature.values()) {
            if (hasFeature(f)) {
                out.add(f);
            }
        }
        return out;
    }

    public void setFeatures(Set<PlanFeature> on) {
        this.features = new ArrayList<>(on.stream().map(Enum::name).sorted().toList());
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }
}

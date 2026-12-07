package com.schoolmanagement.finance;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What one class pays in one session (FEE-2).
 *
 * <p>A null campus means the structure applies to every campus. The same grade
 * genuinely can cost different amounts at different campuses, so the narrower
 * one wins when both exist.
 */
@Entity
@Table(name = "fee_structures")
public class FeeStructure extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /** The amounts are for the whole year and billed by each student's plan (owner, 2026-12-07; V79). */
    @Column(name = "amounts_yearly", nullable = false)
    private boolean amountsYearly;

    public boolean isAmountsYearly() {
        return amountsYearly;
    }

    public void setAmountsYearly(boolean amountsYearly) {
        this.amountsYearly = amountsYearly;
    }

    @OneToMany(mappedBy = "feeStructure", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    private List<FeeStructureItem> items = new ArrayList<>();

    protected FeeStructure() {
        // Required by JPA.
    }

    public FeeStructure(AcademicSession session, SchoolClass schoolClass, String name) {
        this.session = session;
        this.schoolClass = schoolClass;
        this.name = name;
    }

    public void addItem(FeeStructureItem item) {
        item.attachTo(this);
        items.add(item);
    }

    public void clearItems() {
        items.clear();
    }

    public UUID getUuid() {
        return uuid;
    }

    public AcademicSession getSession() {
        return session;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public Campus getCampus() {
        return campus;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public List<FeeStructureItem> getItems() {
        return items;
    }
}

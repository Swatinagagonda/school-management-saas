package com.schoolmanagement.academics.schoolclass;

import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A grade: "Grade 1", "Year 7".
 *
 * <p>Named SchoolClass rather than Class for the obvious reason, and mapped to
 * school_classes because CLASS is reserved in several SQL dialects.
 *
 * <p>Holds no collection of sections. A class has few sections, but the same
 * rule applies as everywhere else: navigate from the owning side or query
 * explicitly, so nothing accidentally loads a graph it does not need.
 */
@Entity
@Table(name = "school_classes")
public class SchoolClass extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    /**
     * Ordinal position: 1 for Grade 1, 12 for Grade 12.
     *
     * <p>Sorting by name puts "Grade 10" before "Grade 2", and promotion needs
     * to know which grade follows this one. Negative values are allowed for
     * pre-primary years such as Nursery.
     */
    @Column(name = "numeric_level", nullable = false)
    private int numericLevel;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected SchoolClass() {
        // Required by JPA.
    }

    public SchoolClass(String name, int numericLevel) {
        this.name = name;
        this.numericLevel = numericLevel;
        this.displayOrder = numericLevel;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void markDeleted() {
        if (deletedAt == null) {
            deletedAt = Instant.now();
        }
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getNumericLevel() {
        return numericLevel;
    }

    public void setNumericLevel(int numericLevel) {
        this.numericLevel = numericLevel;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}

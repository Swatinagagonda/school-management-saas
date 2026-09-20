package com.schoolmanagement.exams;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A grading band for one school (EXM-6).
 *
 * <p>Per school because grading scales are not universal: an A might start at
 * 80 in one school and 90 in another, and some report GPA points while others
 * use letters alone.
 */
@Entity
@Table(name = "grade_bands")
public class GradeBand extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "grade", nullable = false, length = 5)
    private String grade;

    @Column(name = "min_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal minPercentage;

    @Column(name = "max_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal maxPercentage;

    @Column(name = "grade_point", precision = 4, scale = 2)
    private BigDecimal gradePoint;

    @Column(name = "remarks", length = 60)
    private String remarks;

    @Column(name = "is_passing", nullable = false)
    private boolean passing = true;

    protected GradeBand() {
        // Required by JPA.
    }

    public GradeBand(String grade, BigDecimal minPercentage, BigDecimal maxPercentage) {
        this.grade = grade;
        this.minPercentage = minPercentage;
        this.maxPercentage = maxPercentage;
    }

    /**
     * Whether a percentage falls in this band.
     *
     * <p>Inclusive at both ends. Bands are validated as non-overlapping when
     * they are saved, so an inclusive upper bound cannot produce an ambiguous
     * match -- and it avoids the gap that a half-open range leaves at exactly
     * 100.00.
     */
    public boolean contains(BigDecimal percentage) {
        return percentage.compareTo(minPercentage) >= 0
                && percentage.compareTo(maxPercentage) <= 0;
    }

    public boolean overlaps(GradeBand other) {
        return minPercentage.compareTo(other.maxPercentage) <= 0
                && other.minPercentage.compareTo(maxPercentage) <= 0;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getGrade() {
        return grade;
    }

    public void setGrade(String grade) {
        this.grade = grade;
    }

    public BigDecimal getMinPercentage() {
        return minPercentage;
    }

    public void setMinPercentage(BigDecimal minPercentage) {
        this.minPercentage = minPercentage;
    }

    public BigDecimal getMaxPercentage() {
        return maxPercentage;
    }

    public void setMaxPercentage(BigDecimal maxPercentage) {
        this.maxPercentage = maxPercentage;
    }

    public BigDecimal getGradePoint() {
        return gradePoint;
    }

    public void setGradePoint(BigDecimal gradePoint) {
        this.gradePoint = gradePoint;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public boolean isPassing() {
        return passing;
    }

    public void setPassing(boolean passing) {
        this.passing = passing;
    }
}

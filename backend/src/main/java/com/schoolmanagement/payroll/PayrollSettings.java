package com.schoolmanagement.payroll;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * How a school turns attendance into pay.
 *
 * <p>At most one row per school; a school without one uses the defaults: a
 * day's pay is basic / days in the month, and late arrivals cost nothing.
 */
@Entity
@Table(name = "payroll_settings")
public class PayrollSettings extends TenantAware {

    @Enumerated(EnumType.STRING)
    @Column(name = "day_basis", nullable = false, length = 15)
    private DayBasis dayBasis = DayBasis.CALENDAR_DAYS;

    /** Every this many late arrivals in a month cost one day's pay; 0 is off. */
    @Column(name = "lates_per_day_cut", nullable = false)
    private int latesPerDayCut;

    public DayBasis getDayBasis() {
        return dayBasis;
    }

    public void setDayBasis(DayBasis dayBasis) {
        this.dayBasis = dayBasis;
    }

    public int getLatesPerDayCut() {
        return latesPerDayCut;
    }

    public void setLatesPerDayCut(int latesPerDayCut) {
        this.latesPerDayCut = latesPerDayCut;
    }
}

package com.schoolmanagement.attendance;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * One row per school, deciding what "a school day" means here.
 *
 * <p>Which days a school operates is not universal. A Friday-Saturday weekend
 * is normal in much of the region this product targets, so a hardcoded
 * Saturday-Sunday assumption would be wrong out of the box for a large share
 * of customers. It is configuration, not a constant.
 */
@Entity
@Table(name = "attendance_settings")
public class AttendanceSettings extends TenantAware {

    /** Monday to Saturday: the common pattern in the target market. */
    private static final short[] DEFAULT_WORKING_DAYS = {1, 2, 3, 4, 5, 6};

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    /**
     * ISO-8601 weekday numbers: 1 = Monday .. 7 = Sunday.
     *
     * <p>A {@code SMALLINT[]} rather than seven boolean columns, so changing
     * the working week is data rather than a migration. The ISO numbering
     * matches {@link DayOfWeek#getValue()} exactly, which keeps the conversion
     * to and from Java a cast rather than a lookup table.
     */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "working_days", nullable = false)
    private short[] workingDays = DEFAULT_WORKING_DAYS.clone();

    /**
     * Advisory threshold. Nothing is blocked on it.
     *
     * <p>What happens to a student below it is a school policy matter -- it
     * might mean a phone call, a letter, or exam ineligibility -- and software
     * that decided that on the school's behalf would be wrong more often than
     * right.
     */
    @Column(name = "minimum_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal minimumPercentage = new BigDecimal("75.00");

    /** ATT-8. The notification itself arrives with the communication module. */
    @Column(name = "notify_guardian_on_absence", nullable = false)
    private boolean notifyGuardianOnAbsence = false;

    /**
     * ATT-5's "unless overridden".
     *
     * <p>Off by default, because marking a Sunday is usually a mistake rather
     * than an intention.
     */
    @Column(name = "allow_holiday_override", nullable = false)
    private boolean allowHolidayOverride = false;

    protected AttendanceSettings() {
        // Required by JPA.
    }

    /** Defaults for a school that has never opened the settings screen. */
    public static AttendanceSettings defaults() {
        return new AttendanceSettings();
    }

    public boolean isWorkingDay(DayOfWeek day) {
        short value = (short) day.getValue();
        for (short working : workingDays) {
            if (working == value) {
                return true;
            }
        }
        return false;
    }

    public Set<DayOfWeek> workingDaySet() {
        Set<DayOfWeek> days = new LinkedHashSet<>();
        for (short value : workingDays) {
            days.add(DayOfWeek.of(value));
        }
        return days;
    }

    public void setWorkingDaysFrom(Set<DayOfWeek> days) {
        short[] values = new short[days.size()];
        int index = 0;
        for (DayOfWeek day : days.stream().sorted().toList()) {
            values[index++] = (short) day.getValue();
        }
        this.workingDays = values;
    }

    public UUID getUuid() {
        return uuid;
    }

    public short[] getWorkingDays() {
        return workingDays.clone();
    }

    public void setWorkingDays(short[] workingDays) {
        this.workingDays = Arrays.copyOf(workingDays, workingDays.length);
    }

    public BigDecimal getMinimumPercentage() {
        return minimumPercentage;
    }

    public void setMinimumPercentage(BigDecimal minimumPercentage) {
        this.minimumPercentage = minimumPercentage;
    }

    public boolean isNotifyGuardianOnAbsence() {
        return notifyGuardianOnAbsence;
    }

    public void setNotifyGuardianOnAbsence(boolean notifyGuardianOnAbsence) {
        this.notifyGuardianOnAbsence = notifyGuardianOnAbsence;
    }

    public boolean isAllowHolidayOverride() {
        return allowHolidayOverride;
    }

    public void setAllowHolidayOverride(boolean allowHolidayOverride) {
        this.allowHolidayOverride = allowHolidayOverride;
    }
}

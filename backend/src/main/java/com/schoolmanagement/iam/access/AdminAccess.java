package com.schoolmanagement.iam.access;

import com.schoolmanagement.iam.access.AdminFeature.FeesLevel;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** What the principal has switched on for one school admin (V65). No row: only the basics. */
@Entity
@Table(name = "admin_access")
public class AdminAccess extends TenantAware {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "fees_level", nullable = false, length = 8)
    private FeesLevel feesLevel = FeesLevel.NONE;

    /** The names of the switches that are on, other than Fees. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "features", nullable = false, columnDefinition = "jsonb")
    private List<String> features = new ArrayList<>();

    protected AdminAccess() {
    }

    public AdminAccess(Long userId, Set<AdminFeature> on, FeesLevel feesLevel) {
        this.userId = userId;
        change(on, feesLevel);
    }

    public void change(Set<AdminFeature> on, FeesLevel level) {
        this.feesLevel = level;
        this.features = new ArrayList<>(on.stream().map(Enum::name).sorted().toList());
    }

    public Long getUserId() {
        return userId;
    }

    public FeesLevel getFeesLevel() {
        return feesLevel;
    }

    public Set<AdminFeature> on() {
        Set<AdminFeature> on = EnumSet.noneOf(AdminFeature.class);
        for (String name : features) {
            try {
                on.add(AdminFeature.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                // A switch that no longer exists gives nothing.
            }
        }
        return on;
    }
}

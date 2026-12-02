package com.schoolmanagement.iam.access;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** What the principal has switched on for one school admin (V65, V66). No row: only the basics. */
@Entity
@Table(name = "admin_access")
public class AdminAccess extends TenantAware {

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    // fees_level (V65) is no longer read: since V66, Fees is switches of its own. The column keeps its default.

    /** "Admin of" (V69): the admin's campus; null is All campuses. */
    @Column(name = "campus_id")
    private Long campusId;

    /** The names of the switches that are on. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "features", nullable = false, columnDefinition = "jsonb")
    private List<String> features = new ArrayList<>();

    protected AdminAccess() {
    }

    public AdminAccess(Long userId, Set<AdminFeature> on) {
        this.userId = userId;
        change(on);
    }

    public void change(Set<AdminFeature> on) {
        this.features = new ArrayList<>(on.stream().map(Enum::name).sorted().toList());
    }

    public Long getCampusId() {
        return campusId;
    }

    public void setCampusId(Long campusId) {
        this.campusId = campusId;
    }

    public Long getUserId() {
        return userId;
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

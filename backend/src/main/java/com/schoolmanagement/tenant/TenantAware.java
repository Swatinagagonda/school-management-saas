package com.schoolmanagement.tenant;

import com.schoolmanagement.common.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import org.hibernate.annotations.TenantId;

/**
 * Base class for every entity that belongs to a school. Isolation LAYER 3.
 *
 * <p>{@link TenantId} is what makes this work. Hibernate automatically:
 *
 * <ul>
 *   <li>appends {@code AND school_id = ?} to every query for this entity,</li>
 *   <li>populates {@code schoolId} on insert from the current tenant, and</li>
 *   <li>refuses to let the value be changed afterwards.</li>
 * </ul>
 *
 * <p>The point is that a developer cannot forget it. A hand-written
 * {@code findByName} is filtered whether or not anyone remembered to think
 * about tenancy, which is the opposite of the usual arrangement where every
 * new query is a fresh chance to leak data.
 *
 * <p>The field has no setter, deliberately: the tenant is decided by the
 * context, never by the caller.
 */
@MappedSuperclass
public abstract class TenantAware extends BaseEntity {

    @TenantId
    @Column(name = "school_id", nullable = false, updatable = false)
    private Long schoolId;

    /** Read-only. Assigned by Hibernate from the current tenant on insert. */
    public Long getSchoolId() {
        return schoolId;
    }
}

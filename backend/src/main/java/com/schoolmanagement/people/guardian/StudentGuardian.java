package com.schoolmanagement.people.guardian;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * The link between a student and a guardian.
 *
 * <p>A join table with attributes rather than a plain {@code @ManyToMany}: the
 * relationship type and the contact flags belong to the pairing, not to either
 * side. The same man is "Father" to one child and could be "Uncle" to another,
 * and only one guardian per student is the primary contact.
 */
@Entity
@Table(name = "student_guardian")
public class StudentGuardian extends TenantAware {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    /**
     * EAGER, and correct here: this row is only ever loaded in order to show
     * the guardian, so fetching it lazily guarantees a second query every time.
     */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "guardian_id", nullable = false, updatable = false)
    private Guardian guardian;

    @Enumerated(EnumType.STRING)
    @Column(name = "relationship", nullable = false, length = 30)
    private Relationship relationship;

    /** At most one per student, enforced by a partial unique index. */
    @Column(name = "is_primary", nullable = false)
    private boolean primary;

    @Column(name = "is_emergency_contact", nullable = false)
    private boolean emergencyContact;

    @Column(name = "can_pickup", nullable = false)
    private boolean canPickup = true;

    /**
     * Whether this guardian may see this child in the portal.
     *
     * <p>Per link, and off by default. Being linked to a child is not the same
     * as being allowed to read their records: an emergency contact, or a parent
     * under a custody order, is linked but must not see them. Failing closed
     * means a link created without a decision gets the safe answer.
     */
    @Column(name = "portal_access", nullable = false)
    private boolean portalAccess;

    protected StudentGuardian() {
        // Required by JPA.
    }

    public StudentGuardian(Student student, Guardian guardian, Relationship relationship) {
        this.student = student;
        this.guardian = guardian;
        this.relationship = relationship;
    }

    public Student getStudent() {
        return student;
    }

    public Guardian getGuardian() {
        return guardian;
    }

    public Relationship getRelationship() {
        return relationship;
    }

    public void setRelationship(Relationship relationship) {
        this.relationship = relationship;
    }

    public boolean isPrimary() {
        return primary;
    }

    public void setPrimary(boolean primary) {
        this.primary = primary;
    }

    public boolean isEmergencyContact() {
        return emergencyContact;
    }

    public void setEmergencyContact(boolean emergencyContact) {
        this.emergencyContact = emergencyContact;
    }

    public boolean isCanPickup() {
        return canPickup;
    }

    public void setCanPickup(boolean canPickup) {
        this.canPickup = canPickup;
    }

    public boolean isPortalAccess() {
        return portalAccess;
    }

    public void setPortalAccess(boolean portalAccess) {
        this.portalAccess = portalAccess;
    }
}

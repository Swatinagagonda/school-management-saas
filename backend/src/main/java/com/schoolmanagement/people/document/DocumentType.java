package com.schoolmanagement.people.document;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** One document on a school's own list of documents it collects (owner, 2026-11-06). */
@Entity
@Table(name = "document_types")
public class DocumentType extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    /** Whose list: the students' or the staff's (owner, 2026-11-07). */
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "audience", nullable = false, length = 10, updatable = false)
    private DocumentAudience audience = DocumentAudience.STUDENT;

    /** Taken off the list but kept, because a student's record uses it. */
    @Column(name = "archived", nullable = false)
    private boolean archived;

    protected DocumentType() {
    }

    public DocumentType(String name, int displayOrder) {
        this(name, displayOrder, DocumentAudience.STUDENT);
    }

    public DocumentType(String name, int displayOrder, DocumentAudience audience) {
        this.name = name;
        this.displayOrder = displayOrder;
        this.audience = audience;
    }

    public DocumentAudience getAudience() {
        return audience;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public void setDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }

    public boolean isArchived() {
        return archived;
    }

    public void archive() {
        this.archived = true;
    }
}

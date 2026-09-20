package com.schoolmanagement.academics.subject;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A subject in the school's catalogue.
 *
 * <p>Defined once per school, then mapped to the classes that study it via
 * class_subjects. Mathematics is one row, not one per grade -- the marks and
 * elective flag that differ by grade live on the mapping, not here.
 */
@Entity
@Table(name = "subjects")
public class Subject extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "code", nullable = false, length = 20)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 20)
    private SubjectType subjectType = SubjectType.CORE;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Subject() {
        // Required by JPA.
    }

    public Subject(String name, String code, SubjectType subjectType) {
        this.name = name;
        this.code = code;
        this.subjectType = subjectType;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public SubjectType getSubjectType() {
        return subjectType;
    }

    public void setSubjectType(SubjectType subjectType) {
        this.subjectType = subjectType;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}

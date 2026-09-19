package com.schoolmanagement.iam.permission;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A single capability, such as {@code student:create}.
 *
 * <p>Global reference data shared by every school, so it carries no
 * school_id and does not extend BaseEntity: the catalogue is changed by
 * migration, not by users, so audit columns would never be written.
 */
@Entity
@Table(name = "permissions")
public class Permission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code", nullable = false, length = 60, updatable = false)
    private String code;

    @Column(name = "resource", nullable = false, length = 30)
    private String resource;

    @Column(name = "action", nullable = false, length = 30)
    private String action;

    @Column(name = "description", nullable = false, length = 200)
    private String description;

    protected Permission() {
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getResource() {
        return resource;
    }

    public String getAction() {
        return action;
    }

    public String getDescription() {
        return description;
    }
}

package com.schoolmanagement.people.idcard;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * A school's own saved copy of a card look (owner, 2026-12-03, V75): a name, whose cards it is for, and its options
 * as checked JSON (see {@link IdCardStyleOptions}). Options only, never free positions.
 */
@Entity
@Table(name = "id_card_styles")
public class IdCardStyle extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "kind", nullable = false, length = 10, updatable = false)
    private String kind;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "options", nullable = false, columnDefinition = "jsonb")
    private String options;

    /** A draft saved while editing (V93, first V80; owner 2026-12-12): never printed; null when there is none. */
    @Column(name = "draft_name", length = 60)
    private String draftName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "draft_options", columnDefinition = "jsonb")
    private String draftOptions;

    @Column(name = "draft_saved_at")
    private Instant draftSavedAt;

    protected IdCardStyle() {
    }

    public IdCardStyle(BuiltInDesigns.Kind kind, String name, String options) {
        this.kind = kind.name();
        this.name = name;
        this.options = options;
    }

    /** Saving the style itself takes in the draft's changes: the draft is gone. */
    public void change(String name, String options) {
        this.name = name;
        this.options = options;
        discardDraft();
    }

    public void saveDraft(String name, String options, Instant at) {
        this.draftName = name;
        this.draftOptions = options;
        this.draftSavedAt = at;
    }

    public void discardDraft() {
        this.draftName = null;
        this.draftOptions = null;
        this.draftSavedAt = null;
    }

    public String getDraftName() {
        return draftName;
    }

    public String getDraftOptions() {
        return draftOptions;
    }

    public Instant getDraftSavedAt() {
        return draftSavedAt;
    }

    public UUID getUuid() {
        return uuid;
    }

    public BuiltInDesigns.Kind getKind() {
        return BuiltInDesigns.Kind.valueOf(kind);
    }

    public String getName() {
        return name;
    }

    public String getOptions() {
        return options;
    }
}

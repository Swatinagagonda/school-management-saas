package com.schoolmanagement.people.idcard;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

/** A school's own card design (V63): a copy of a ready-made one, or a blank card, then changed in the designer. */
@Entity
@Table(name = "id_card_designs")
public class SavedCardDesign extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private BuiltInDesigns.Kind kind;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "layout", nullable = false, columnDefinition = "jsonb")
    private CardLayout layout;

    protected SavedCardDesign() {
    }

    public SavedCardDesign(BuiltInDesigns.Kind kind, String name, CardLayout layout) {
        this.kind = kind;
        this.name = name;
        this.layout = layout;
    }

    public UUID getUuid() {
        return uuid;
    }

    public BuiltInDesigns.Kind getKind() {
        return kind;
    }

    public String getName() {
        return name;
    }

    public CardLayout getLayout() {
        return layout;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public void change(CardLayout newLayout) {
        this.layout = newLayout;
    }
}

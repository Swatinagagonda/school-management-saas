package com.schoolmanagement.people.idcard;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Which design prints for student or staff cards (V63): a ready-made design's id, or a saved design's uuid. */
@Entity
@Table(name = "id_card_design_defaults")
public class CardDesignDefault extends TenantAware {

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private BuiltInDesigns.Kind kind;

    @Column(name = "design_ref", nullable = false, length = 60)
    private String designRef;

    protected CardDesignDefault() {
    }

    public CardDesignDefault(BuiltInDesigns.Kind kind, String designRef) {
        this.kind = kind;
        this.designRef = designRef;
    }

    public BuiltInDesigns.Kind getKind() {
        return kind;
    }

    public String getDesignRef() {
        return designRef;
    }

    public void point(String ref) {
        this.designRef = ref;
    }
}

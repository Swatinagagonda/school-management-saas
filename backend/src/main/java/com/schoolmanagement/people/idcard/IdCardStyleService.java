package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * A school's saved card styles (owner, 2026-12-03, step 1 of the style editor): list, save a new one, change one,
 * remove one. At most {@value IdCardStylePolicy#MAX_STYLES} per school; each name once per kind of card; every option
 * checked; each change recorded. Kept to the school in view by the database (V75) as well as here.
 */
@Service
public class IdCardStyleService {

    public static final String STYLE_SAVED = "ID_CARD_STYLE_SAVED";
    public static final String STYLE_REMOVED = "ID_CARD_STYLE_REMOVED";
    public static final String DRAFT_SAVED = "ID_CARD_STYLE_DRAFT_SAVED";
    public static final String DRAFT_DISCARDED = "ID_CARD_STYLE_DRAFT_DISCARDED";

    /** A saved style as the page shows it. */
    public record StyleView(UUID id, BuiltInDesigns.Kind kind, String name, IdCardStyleOptions options, Instant changedAt,
                            Draft draft) {
        public StyleView(UUID id, BuiltInDesigns.Kind kind, String name, IdCardStyleOptions options, Instant changedAt) {
            this(id, kind, name, options, changedAt, null);
        }
    }

    /** A style's draft (V93, first V80; owner 2026-12-12): saved while editing, never printed. */
    public record Draft(String name, IdCardStyleOptions options, Instant savedAt) {
    }

    private final IdCardStyleRepository styles;
    private final AuditLogService audit;
    private final ObjectMapper json;
    private final IdCardDesignService design;
    private final IdCardService idCards;

    public IdCardStyleService(IdCardStyleRepository styles, AuditLogService audit, ObjectMapper json,
                              IdCardDesignService design, IdCardService idCards) {
        this.styles = styles;
        this.audit = audit;
        this.json = json;
        this.design = design;
        this.idCards = idCards;
    }

    /** This saved style prints for its kind of card from now on. */
    @Transactional
    public IdCardDesignService.DesignView makeDefault(UUID id) {
        IdCardStyle style = find(id);
        return design.makeStyleDefault(style.getKind(), style.getUuid());
    }

    /**
     * "Use for printing" (easy flow step 6, 2026-12-06): saves the style's name and options and makes it print for
     * its kind of card, in one go. One transaction: if either part is refused, neither is kept.
     */
    @Transactional
    public IdCardDesignService.DesignView saveAndUse(UUID id, String name, IdCardStyleOptions options) {
        change(id, name, options);
        return makeDefault(id);
    }

    /** One sample card in this saved style, on A4. Saves nothing. */
    @Transactional(readOnly = true)
    public byte[] tryPrint(UUID id) {
        find(id);
        return idCards.tryPrintStyle(id);
    }

    @Transactional(readOnly = true)
    public List<StyleView> list() {
        TenantContext.require();
        return styles.findAllByOrderByKindAscNameAsc().stream().map(this::view).toList();
    }

    @Transactional
    public StyleView create(BuiltInDesigns.Kind kind, String name, IdCardStyleOptions options) {
        TenantContext.require();
        if (styles.count() >= IdCardStylePolicy.MAX_STYLES) {
            throw new BusinessRuleException("A school can keep up to " + IdCardStylePolicy.MAX_STYLES
                    + " card styles. Delete one you no longer use, then try again.");
        }
        String tidy = name(name);
        if (styles.existsByKindAndNameIgnoreCase(kind.name(), tidy)) {
            throw new BusinessRuleException("There is already a " + whose(kind) + " card style called \"" + tidy + "\".");
        }
        IdCardStyle style = styles.save(new IdCardStyle(kind, tidy, write(IdCardStylePolicy.check(kind, options))));
        audit.record(STYLE_SAVED, "ID_CARD_STYLE", style.getUuid().toString(), null, Map.of("name", tidy, "kind", kind.name()));
        return view(style);
    }

    @Transactional
    public StyleView change(UUID id, String name, IdCardStyleOptions options) {
        IdCardStyle style = find(id);
        String tidy = name(name);
        if (!tidy.equalsIgnoreCase(style.getName())
                && styles.existsByKindAndNameIgnoreCase(style.getKind().name(), tidy)) {
            throw new BusinessRuleException("There is already a " + whose(style.getKind()) + " card style called \"" + tidy + "\".");
        }
        Map<String, Object> before = Map.of("name", style.getName());
        style.change(tidy, write(IdCardStylePolicy.check(style.getKind(), options)));
        styles.save(style);
        audit.record(STYLE_SAVED, "ID_CARD_STYLE", style.getUuid().toString(), before, Map.of("name", tidy));
        return view(style);
    }

    /**
     * "Save as draft" (owner, 2026-12-12): keeps the changes with the style without changing it, so what prints stays
     * as it is. Checked like a save, so a draft can always be saved for real later. One draft per style; a new one
     * replaces it.
     */
    @Transactional
    public StyleView saveDraft(UUID id, String name, IdCardStyleOptions options) {
        IdCardStyle style = find(id);
        String tidy = name(name);
        style.saveDraft(tidy, write(IdCardStylePolicy.check(style.getKind(), options)), Instant.now());
        styles.save(style);
        audit.record(DRAFT_SAVED, "ID_CARD_STYLE", style.getUuid().toString(), null, Map.of("name", tidy));
        return view(style);
    }

    /** "Discard draft": the style stays as it was saved. */
    @Transactional
    public StyleView discardDraft(UUID id) {
        IdCardStyle style = find(id);
        if (style.getDraftOptions() != null) {
            style.discardDraft();
            styles.save(style);
            audit.record(DRAFT_DISCARDED, "ID_CARD_STYLE", style.getUuid().toString(), null, Map.of("name", style.getName()));
        }
        return view(style);
    }

    @Transactional
    public void remove(UUID id) {
        IdCardStyle style = find(id);
        // Removing the style that prints puts the look back for that kind of card.
        design.forgetStyle(style.getUuid());
        styles.delete(style);
        audit.record(STYLE_REMOVED, "ID_CARD_STYLE", style.getUuid().toString(), Map.of("name", style.getName()), null);
    }

    // =====================================================================

    /** This school's style, or not found: another school's is never found (row-level security), and checked here too. */
    private IdCardStyle find(UUID id) {
        Long school = TenantContext.require();
        return styles.findByUuid(id)
                .filter(s -> Objects.equals(s.getSchoolId(), school))
                .orElseThrow(() -> ResourceNotFoundException.of("Card style", id));
    }

    private static String name(String name) {
        String tidy = name == null ? "" : name.strip();
        if (tidy.isEmpty()) {
            throw new BusinessRuleException("Give the style a name.");
        }
        if (tidy.length() > 60) {
            throw new BusinessRuleException("Keep the name under 60 characters.");
        }
        return tidy;
    }

    private static String whose(BuiltInDesigns.Kind kind) {
        return kind == BuiltInDesigns.Kind.STAFF ? "staff" : "student";
    }

    private String write(IdCardStyleOptions options) {
        return json.writeValueAsString(options);
    }

    private StyleView view(IdCardStyle style) {
        Draft draft = style.getDraftOptions() == null ? null : new Draft(style.getDraftName(),
                json.readValue(style.getDraftOptions(), IdCardStyleOptions.class), style.getDraftSavedAt());
        return new StyleView(style.getUuid(), style.getKind(), style.getName(),
                json.readValue(style.getOptions(), IdCardStyleOptions.class), style.getUpdatedAt(), draft);
    }
}

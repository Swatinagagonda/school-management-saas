package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.idcard.BuiltInDesigns.Kind;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * ID cards › Design (owner, 2026-11-30, step A): the ready-made designs and the school's own, for student cards and
 * staff cards apart. Copy a design to change it, start from a blank card, choose which design prints, try one on a
 * sample card, delete a copy. Changing a design's contents is the designer (step B).
 */
@Service
public class CardDesignsService {

    /** More than this many saved designs of one kind is far past any real need. */
    static final int MAX_SAVED = 30;

    public record DesignSummary(String id, String name, String description, boolean builtIn, boolean classic,
                                boolean isDefault, boolean portrait, boolean twoSided, double widthMm,
                                double heightMm) {
    }

    public record Picture(byte[] png) {
    }

    public record TryPrint(String fileName, byte[] pdf) {
    }

    private final SavedCardDesignRepository saved;
    private final CardDesignDefaultRepository defaults;
    private final CardDesignStore store;
    private final IdCardService cards;

    public CardDesignsService(SavedCardDesignRepository saved, CardDesignDefaultRepository defaults,
                              CardDesignStore store, IdCardService cards) {
        this.saved = saved;
        this.defaults = defaults;
        this.store = store;
        this.cards = cards;
    }

    @Transactional(readOnly = true)
    public List<DesignSummary> list(Kind kind) {
        String chosen = store.defaultId(kind);
        List<DesignSummary> list = new ArrayList<>();
        for (BuiltInDesigns.BuiltIn b : BuiltInDesigns.all(kind)) {
            list.add(summary(b.id(), b.name(), b.description(), true, b.layout(), chosen));
        }
        for (SavedCardDesign d : saved.findByKindOrderByIdAsc(kind)) {
            list.add(summary(d.getUuid().toString(), d.getName(), null, false, d.getLayout(), chosen));
        }
        return list;
    }

    /** A copy to change; Classic is changed on its own page, so it is not copied. */
    @Transactional
    public DesignSummary copy(Kind kind, String id) {
        CardDesignStore.Found from = found(kind, id);
        if (from.classic()) {
            throw new BusinessRuleException("Classic is changed with its own colour, logo and detail choices. "
                    + "Copy one of the other designs to change it freely.");
        }
        roomForOneMore(kind);
        SavedCardDesign copy = saved.save(new SavedCardDesign(kind, copyName(from.name()), from.layout()));
        return summary(copy.getUuid().toString(), copy.getName(), null, false, copy.getLayout(), store.defaultId(kind));
    }

    /** A blank card, standing or lying, to design from nothing. */
    @Transactional
    public DesignSummary blank(Kind kind, boolean portrait) {
        roomForOneMore(kind);
        String name = portrait ? "Blank (upright)" : "Blank (sideways)";
        SavedCardDesign blank = saved.save(new SavedCardDesign(kind, name, BuiltInDesigns.blank(portrait)));
        return summary(blank.getUuid().toString(), blank.getName(), null, false, blank.getLayout(),
                store.defaultId(kind));
    }

    /** The design that prints from now on, for this kind of card. */
    @Transactional
    public List<DesignSummary> makeDefault(Kind kind, String id) {
        CardDesignStore.Found design = found(kind, id);
        CardDesignDefault current = defaults.findByKind(kind).orElse(null);
        if (current == null) {
            defaults.save(new CardDesignDefault(kind, design.id()));
        } else {
            current.point(design.id());
        }
        return list(kind);
    }

    /** Only the school's own designs can be deleted. If it was the one printing, Classic prints again. */
    @Transactional
    public List<DesignSummary> delete(Kind kind, String id) {
        SavedCardDesign design = own(kind, id);
        defaults.findByKind(kind).filter(d -> d.getDesignRef().equals(design.getUuid().toString()))
                .ifPresent(defaults::delete);
        saved.delete(design);
        return list(kind);
    }

    /** One side of a design on a real card from the school (or a made-up one), as a picture. */
    @Transactional(readOnly = true)
    public Picture preview(Kind kind, String id, IdCardLayoutPdf.Side side) {
        CardDesignStore.Found design = found(kind, id);
        if (design.classic()) {
            if (side == IdCardLayoutPdf.Side.BACK) {
                throw new BusinessRuleException("Classic is printed on the front only.");
            }
            byte[] pdf = IdCardPdf.write(cards.classicTemplate(), cards.schoolParts(), List.of(cards.sampleCard(kind)));
            return new Picture(IdCardPreview.ofCard(pdf).png());
        }
        if (side == IdCardLayoutPdf.Side.BACK && design.layout().back() == null) {
            throw new BusinessRuleException("This design is printed on the front only.");
        }
        byte[] pdf = IdCardLayoutPdf.single(design.layout(), cards.schoolParts(), cards.sampleCard(kind), side);
        return new Picture(IdCardPreview.ofFirstPage(pdf).png());
    }

    /** "Try print": one sample card on an A4 sheet, front and back, exactly as the real cards will print. */
    @Transactional(readOnly = true)
    public TryPrint tryPrint(Kind kind, String id) {
        CardDesignStore.Found design = found(kind, id);
        List<IdCardPdf.Card> one = List.of(cards.sampleCard(kind));
        byte[] pdf = design.classic()
                ? IdCardPdf.write(cards.classicTemplate(), cards.schoolParts(), one)
                : IdCardLayoutPdf.sheets(design.layout(), cards.schoolParts(), one, "Try print");
        return new TryPrint("try-print-" + design.name().replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "")
                .toLowerCase() + ".pdf", pdf);
    }

    // =====================================================================

    private CardDesignStore.Found found(Kind kind, String id) {
        return store.find(kind, id).orElseThrow(() -> ResourceNotFoundException.of("Card design", id));
    }

    private SavedCardDesign own(Kind kind, String id) {
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("A ready-made design cannot be deleted.");
        }
        return saved.findByUuid(uuid).filter(d -> d.getKind() == kind)
                .orElseThrow(() -> ResourceNotFoundException.of("Card design", id));
    }

    private void roomForOneMore(Kind kind) {
        if (saved.findByKindOrderByIdAsc(kind).size() >= MAX_SAVED) {
            throw new BusinessRuleException("You have " + MAX_SAVED + " designs already. Delete one you no longer use.");
        }
    }

    private static String copyName(String name) {
        String copy = name + " (copy)";
        return copy.length() > 100 ? copy.substring(0, 100) : copy;
    }

    private static DesignSummary summary(String id, String name, String description, boolean builtIn,
                                         CardLayout layout, String chosen) {
        boolean classic = layout == null;
        return new DesignSummary(id, name, description, builtIn, classic, id.equals(chosen),
                classic || layout.portrait(), !classic && layout.back() != null,
                classic ? CardLayout.SHORT : layout.widthMm(), classic ? CardLayout.LONG : layout.heightMm());
    }
}

package com.schoolmanagement.people.idcard;

import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Finds a design by its id (a ready-made design's id, or a saved design's uuid) and which one prints. Classic --
 * the card printed before the designer -- has no layout: {@code Found.layout} is null for it.
 */
@Component
public class CardDesignStore {

    record Found(String id, String name, boolean builtIn, CardLayout layout) {
        boolean classic() {
            return layout == null;
        }
    }

    private final SavedCardDesignRepository saved;
    private final CardDesignDefaultRepository defaults;

    public CardDesignStore(SavedCardDesignRepository saved, CardDesignDefaultRepository defaults) {
        this.saved = saved;
        this.defaults = defaults;
    }

    Optional<Found> find(BuiltInDesigns.Kind kind, String id) {
        if (id == null) {
            return Optional.empty();
        }
        Optional<Found> builtIn = BuiltInDesigns.find(kind, id).map(b -> new Found(b.id(), b.name(), true, b.layout()));
        if (builtIn.isPresent()) {
            return builtIn;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return saved.findByUuid(uuid).filter(d -> d.getKind() == kind)
                .map(d -> new Found(d.getUuid().toString(), d.getName(), false, d.getLayout()));
    }

    /** The id of the design that prints; Classic when the school has not chosen, or its choice was deleted. */
    String defaultId(BuiltInDesigns.Kind kind) {
        return defaults.findByKind(kind).map(CardDesignDefault::getDesignRef)
                .filter(ref -> find(kind, ref).isPresent())
                .orElse(BuiltInDesigns.CLASSIC);
    }

    /** The design that prints. */
    Found printing(BuiltInDesigns.Kind kind) {
        return find(kind, defaultId(kind)).orElseThrow();
    }
}

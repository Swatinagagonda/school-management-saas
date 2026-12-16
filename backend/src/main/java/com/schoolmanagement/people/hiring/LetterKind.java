package com.schoolmanagement.people.hiring;

/** The hiring letters, each with its own serial prefix (OFFER-2026-0001). */
public enum LetterKind {
    OFFER("OFFER"),
    JOINING("JOIN"),
    EXPERIENCE("EXP");

    private final String prefix;

    LetterKind(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }
}

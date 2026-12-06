package com.schoolmanagement.people.idcard;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * The style editor's eight colour themes (easy flow step 3, 2026-12-06), as in frontend/src/features/idcards/
 * cardThemes.ts: each must pass the server's own readable-text rule, on a plain background and on a gradient.
 */
class IdCardThemesTest {

    /** Name, main, second, text, background: the same values as the editor's themes. */
    private static final List<List<String>> THEMES = List.of(
            List.of("Navy and gold", "#0D2B54", "#F2B705", "#111827", "#FFFFFF"),
            List.of("Forest", "#1F5130", "#A7D7B0", "#10261A", "#F4FAF5"),
            List.of("Maroon", "#7A1F2B", "#F3C9A5", "#2A0E12", "#FFF8F3"),
            List.of("Royal blue", "#1E3A8A", "#BFD3FF", "#0F172A", "#F5F8FF"),
            List.of("Teal", "#0F5E63", "#9ED9D5", "#0B2A2C", "#F2FBFA"),
            List.of("Plum", "#5B2A6E", "#E2C6EE", "#241029", "#FBF6FD"),
            List.of("Charcoal", "#2F3640", "#D9DDE2", "#111317", "#FFFFFF"),
            List.of("Saffron", "#9A3412", "#FDD9A0", "#2B1306", "#FFFBF2"));

    @Test
    @DisplayName("every colour theme is accepted by the server's checks, plain and gradient, on student and staff cards")
    void everyThemePasses() {
        for (List<String> t : THEMES) {
            for (String background : List.of("PLAIN", "GRADIENT")) {
                for (BuiltInDesigns.Kind kind : BuiltInDesigns.Kind.values()) {
                    IdCardStyleOptions options = new IdCardStyleOptions(null, t.get(1), t.get(2), t.get(3), t.get(4),
                            background, null, List.of(), null, null, null, null, null, null, null, null, null, null,
                            null, null, null);
                    assertThatCode(() -> IdCardStylePolicy.check(kind, options)).as(t.get(0) + " " + background)
                            .doesNotThrowAnyException();
                }
            }
        }
    }
}

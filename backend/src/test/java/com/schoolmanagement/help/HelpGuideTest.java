package com.schoolmanagement.help;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

/** The app's own guide (owner, 2026-11-07): read from help/guide.json, and searched by plain words. */
@DisplayName("Help guide")
class HelpGuideTest {

    private final HelpGuide guide = new HelpGuide();

    @Test
    @DisplayName("about thirty entries, each with a unique id, a title, a place in the menu and steps")
    void entries() {
        assertThat(guide.entries()).hasSizeBetween(28, 40);
        assertThat(new HashSet<>(guide.entries().stream().map(HelpGuide.Entry::id).toList())).hasSameSizeAs(guide.entries());
        assertThat(guide.entries()).allSatisfy(e -> {
            assertThat(e.title()).isNotBlank();
            assertThat(e.area()).isNotBlank();
            assertThat(e.text()).isNotBlank();
        });
    }

    @Test
    @DisplayName("a question finds its entry first; plurals and small words do not matter")
    void search() {
        assertThat(guide.search("How do I print ID cards?", 4)).first().extracting(HelpGuide.Entry::id).isEqualTo("id-cards");
        assertThat(guide.search("where do I enter the marks", 4)).first().extracting(HelpGuide.Entry::id).isEqualTo("enter-marks");
        assertThat(guide.search("collect fees", 4)).extracting(HelpGuide.Entry::id).contains("collect-fee");
    }

    @Test
    @DisplayName("a question about something not in the guide finds nothing")
    void nothing() {
        assertThat(guide.search("weather tomorrow", 4)).isEmpty();
        assertThat(guide.search("how do I", 4)).isEmpty();
    }
}

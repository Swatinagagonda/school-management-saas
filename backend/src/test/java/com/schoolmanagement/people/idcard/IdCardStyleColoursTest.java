package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The style editor's Colours tab (step 4, 2026-12-03): text and background colours, gradient, and the font. */
class IdCardStyleColoursTest {

    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School", "MG Road, Mysuru",
            null, null, null, "2026-2027", null);
    private static final List<IdCardPdf.Card> NAMES = List.of(
            new IdCardPdf.Card("ಅನನ್ಯಾ ರಾವ್", "Grade 5 – A", "3", null, null),
            new IdCardPdf.Card("आरव शर्मा", "Grade 5 – A", "4", "O+", null),
            new IdCardPdf.Card("Lakshmi ಲಕ್ಷ್ಮಿ", "Grade 5 – A", "5", null, null));

    private static IdCardStyleOptions options(String text, String background, String kind, String font, String second) {
        return new IdCardStyleOptions("UPRIGHT", null, second, text, background, kind, font,
                List.of("CLASS_SECTION", "ROLL_NUMBER"), null, null, null, null, null, null, null, null, null, null,
                null, null, null);
    }

    @Test
    @DisplayName("Noto Serif cards print Kannada and Hindi names, searchable, in Noto Serif's own Kannada and Devanagari fonts")
    void serifPrintsIndianNames() throws IOException {
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options(null, null, null, "NOTO_SERIF", null));
        assertThat(layout.font()).isEqualTo("NOTO_SERIF");
        byte[] pdf = IdCardLayoutPdf.sheets(layout, SCHOOL, NAMES, "ID cards");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("ಅನನ್ಯಾ ರಾವ್", "आरव शर्मा", "ಲಕ್ಷ್ಮಿ");
            Set<String> fonts = fonts(doc);
            assertThat(fonts).anyMatch(f -> f.contains("NotoSerifKannada"))
                    .anyMatch(f -> f.contains("NotoSerifDevanagari"))
                    .noneMatch(f -> f.contains("NotoSans"));
        }
    }

    @Test
    @DisplayName("without a font choice, cards stay in Noto Sans, as before")
    void sansByDefault() throws IOException {
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options(null, null, null, null, null));
        assertThat(layout.font()).isEqualTo("NOTO_SANS");
        try (PDDocument doc = Loader.loadPDF(IdCardLayoutPdf.sheets(layout, SCHOOL, NAMES, "ID cards"))) {
            assertThat(fonts(doc)).anyMatch(f -> f.contains("NotoSansKannada")).noneMatch(f -> f.contains("NotoSerif"));
        }
    }

    @Test
    @DisplayName("the name and details take the text colour; the card takes the background colour")
    void textAndBackground() {
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options("#1F3A2B", "#FFF8E7", "PLAIN", null, null));
        assertThat(layout.background()).isEqualTo("#FFF8E7");
        assertThat(layout.front()).filteredOn(l -> "Name".equals(l.name())).singleElement()
                .extracting(CardLayout.Layer::color).isEqualTo("#1F3A2B");
        assertThat(layout.front()).noneMatch(l -> "#111827".equalsIgnoreCase(l.color()));
        assertThat(layout.front()).noneMatch(l -> l.name().startsWith("Gradient"));
    }

    @Test
    @DisplayName("a gradient runs behind everything, from the background colour at the top to the second colour at the bottom")
    void gradient() {
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options("#111827", "#FFFFFF", "GRADIENT", null, "#F2B705"));
        List<CardLayout.Layer> bands = layout.front().stream().filter(l -> l.name().startsWith("Gradient")).toList();
        assertThat(bands).hasSizeGreaterThan(10);
        assertThat(layout.front().subList(0, bands.size())).isEqualTo(bands);
        assertThat(bands.getFirst().fill()).isEqualTo("#FFFFFF");
        assertThat(bands.getLast().fill()).isEqualTo("#F2B705");
    }

    @Test
    @DisplayName("light writing on a dark card: the pale details box takes the card colour, so the details stay readable")
    void lightTextOnDark() {
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options("#FFFFFF", "#102030", "PLAIN", null, null));
        assertThat(layout.front()).filteredOn(l -> "Details box".equals(l.name())).singleElement()
                .extracting(CardLayout.Layer::fill).isEqualTo("#102030");
        assertThat(layout.front()).noneMatch(l -> "#4B5563".equalsIgnoreCase(l.color()));
    }

    @Test
    @DisplayName("unreadable text is refused: on the background, and on a gradient's far end; only the offered fonts")
    void refused() {
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options("#EEEEEE", "#FFFFFF", "PLAIN", null, null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("hard to read on this background");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options("#111827", "#FFFFFF", "GRADIENT", null, "#0D2B54")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("gradient");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, null, "COMIC_SANS", null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("fonts offered");
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options("#111827", "#FFFFFF", "GRADIENT", "NOTO_SERIF", "#F2B705")).font()).isEqualTo("NOTO_SERIF");
    }

    /** Every font in the document: on its pages and in any drawings placed on them. */
    private static Set<String> fonts(PDDocument doc) throws IOException {
        Set<String> names = new TreeSet<>();
        for (PDPage page : doc.getPages()) {
            collect(page.getResources(), names);
        }
        return names;
    }

    private static void collect(PDResources resources, Set<String> names) throws IOException {
        if (resources == null) {
            return;
        }
        for (COSName name : resources.getFontNames()) {
            names.add(resources.getFont(name).getName());
        }
        for (COSName name : resources.getXObjectNames()) {
            if (resources.getXObject(name) instanceof PDFormXObject form) {
                collect(form.getResources(), names);
            }
        }
    }
}

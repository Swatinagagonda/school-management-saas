package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The style editor's Details tab (step 5, 2026-12-03): own lines, corners and border. */
class IdCardStyleDetailsTest {

    private static final List<String> LINES = List.of("Learn, lead, serve", "In an emergency call 080 2345 6789",
            "ಕಲಿಯಿರಿ, ಬೆಳೆಯಿರಿ");

    private static IdCardStyleOptions options(String orientation, String background, List<String> lines,
                                              String corners, String border, boolean back) {
        return new IdCardStyleOptions(orientation, "#7A1F2B", null, null, null, background, null,
                List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL"), lines, null, null, null, null,
                null, null, null, corners, border, back, null, null);
    }

    @Test
    @DisplayName("up to three own lines print above the foot, and the photo, name and details make room without overlapping")
    void ownLinesFit() {
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            for (String background : List.of("PLAIN", "PICTURE")) {
                CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                        options(orientation, background, LINES, null, null, false));
                List<CardLayout.Layer> lines = layout.front().stream().filter(l -> l.name().startsWith("Own line")).toList();
                assertThat(lines).extracting(CardLayout.Layer::text).containsExactlyElementsOf(LINES);
                double firstLine = lines.getFirst().y();
                double lastBottom = lines.getLast().y() + lines.getLast().h();
                double foot = layout.front().stream().filter(l -> "Foot".equals(l.name())).mapToDouble(CardLayout.Layer::y)
                        .findFirst().orElse(layout.heightMm());
                assertThat(lastBottom).as(orientation + " " + background + ": lines above the foot").isLessThanOrEqualTo(foot);
                CardLayout.Layer photo = layout.front().stream().filter(l -> l.type() == CardLayout.Type.PHOTO)
                        .findFirst().orElseThrow();
                assertThat(layout.front()).as(orientation + " " + background + ": nothing runs into the lines")
                        .filteredOn(l -> l.y() >= photo.y() && !l.name().startsWith("Own line")
                                && !"Lines box".equals(l.name()) && !"Foot".equals(l.name())
                                && l.type() != CardLayout.Type.PICTURE)
                        .allMatch(l -> l.y() + l.h() <= firstLine + 0.01);
                if ("PICTURE".equals(background)) {
                    assertThat(layout.front()).anyMatch(l -> "Lines box".equals(l.name()));
                }
            }
        }
    }

    @Test
    @DisplayName("the own lines are in the printed card, Kannada too; without lines the card is as before")
    void ownLinesPrint() throws IOException {
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options("UPRIGHT", null, LINES, null, null, false));
        IdCardPdf.School school = new IdCardPdf.School("Greenfield Public School", null, null, null, null, null, null);
        byte[] pdf = IdCardLayoutPdf.sheets(layout, school,
                List.of(new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", null)), "ID cards");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("Learn, lead, serve", "080 2345 6789", "ಕಲಿಯಿರಿ");
        }
        CardLayout plain = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options("UPRIGHT", null, List.of(), null, null, false));
        assertThat(plain.front()).noneMatch(l -> l.name().startsWith("Own line"));
        assertThat(plain.front()).filteredOn(l -> l.type() == CardLayout.Type.PHOTO).singleElement()
                .satisfies(p -> assertThat(p.h()).isEqualTo(29));
    }

    @Test
    @DisplayName("own lines are checked: blank ones dropped, at most three, each at most 60 characters")
    void ownLinesChecked() {
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, List.of("Motto", "  ", "Call us"), null, null, false)).customLines())
                .containsExactly("Motto", "Call us");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, List.of("a", "b", "c", "d"), null, null, false)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Up to 3 lines");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, List.of("x".repeat(61)), null, null, false)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("60 characters");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, null, "OVAL", null, false))).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, null, null, "DOTTED", false))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("square or rounded corners; a thin or thick border in the main colour on both sides, none by default")
    void cornersAndBorder() {
        assertThat(IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options("UPRIGHT", null, null, "SQUARE", null, true)).cornerMm()).isZero();
        CardLayout rounded = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                options("SIDEWAYS", null, null, null, null, true));
        assertThat(rounded.cornerMm()).isEqualTo(3);
        assertThat(rounded.front()).noneMatch(l -> "Border".equals(l.name()));

        for (String border : List.of("THIN", "THICK")) {
            CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STAFF,
                    options("UPRIGHT", null, null, null, border, true));
            for (List<CardLayout.Layer> side : List.of(card.front(), card.back())) {
                assertThat(side.getLast()).as("drawn last, on top").satisfies(b -> {
                    assertThat(b.name()).isEqualTo("Border");
                    assertThat(b.stroke()).isEqualTo("#7A1F2B");
                    assertThat(b.fill()).isNull();
                    assertThat(b.strokeWidth()).isEqualTo("THIN".equals(border) ? 0.4 : 1.0);
                });
            }
        }
    }

    @Test
    @DisplayName("a student card with own lines, a border and square corners still has no QR code or barcode")
    void noCodeOnStudentCards() {
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                    options(orientation, "PLAIN", LINES, "SQUARE", "THICK", true));
            List<CardLayout.Layer> all = new ArrayList<>(card.front());
            all.addAll(card.back());
            assertThat(all).noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
        }
    }
}

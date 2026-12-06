package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The print sheet and the card-full guard (owner, 2026-12-06, audit group 2): a 2 mm gap between cards with cut marks
 * at their corners; cards stay 85.6 x 54 mm and never split across pages; a "Photo" box where there is no photo; an
 * upright card with many details takes one line of the school's own words.
 */
class IdCardSheetTest {

    private static final float MM = 72f / 25.4f;
    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School", null, null, null,
            null, "2026-2027", null);

    private static CardLayout upright() {
        return IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options("UPRIGHT", List.of("CLASS_SECTION"), null));
    }

    private static CardLayout sideways() {
        return IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options("SIDEWAYS", List.of("CLASS_SECTION"), null));
    }

    private static IdCardStyleOptions options(String orientation, List<String> details, List<String> lines) {
        return new IdCardStyleOptions(orientation, null, null, null, null, null, null, details, lines, null, null, null,
                null, null, null, null, null, null, true, null, null);
    }

    private static List<IdCardPdf.Card> cards(int n) {
        List<IdCardPdf.Card> cards = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            cards.add(new IdCardPdf.Card("Pupil " + (i + 1), "Grade 5 – A", String.valueOf(i + 1), "O+", null));
        }
        return cards;
    }

    @Test
    @DisplayName("as many cards to a page as before: 9 upright, 10 sideways; the cards stay 85.6 x 54 mm")
    void perPage() {
        assertThat(IdCardLayoutPdf.grid(upright())).containsExactly(3, 3);
        assertThat(IdCardLayoutPdf.grid(sideways())).containsExactly(2, 5);
        assertThat(upright().widthMm()).isEqualTo(53.98);
        assertThat(upright().heightMm()).isEqualTo(85.6);
        assertThat(IdCardPdf.ACROSS * IdCardPdf.DOWN).as("Classic").isEqualTo(9);
        assertThat(IdCardPdf.WIDTH / MM).isCloseTo(53.98f, org.assertj.core.data.Offset.offset(0.01f));
    }

    @Test
    @DisplayName("a 2 mm gap between cards, the sheet still centred and within its margins")
    void gap() {
        for (CardLayout layout : List.of(upright(), sideways())) {
            int[] grid = IdCardLayoutPdf.grid(layout);
            float[] first = IdCardLayoutPdf.firstSlot(layout);
            float w = first[2];
            float h = first[3];
            float used = grid[0] * w + (grid[0] - 1) * IdCardPdf.GAP;
            assertThat(first[0] * 2 + used).isCloseTo(595.28f, org.assertj.core.data.Offset.offset(0.1f));
            assertThat(first[0]).as("inside the margin").isGreaterThanOrEqualTo(8 * MM - 0.1f);
            assertThat(first[1]).as("inside the margin").isGreaterThanOrEqualTo(8 * MM - 0.1f);
            assertThat(IdCardPdf.GAP / MM).isCloseTo(2f, org.assertj.core.data.Offset.offset(0.01f));
            assertThat(h).isPositive();
        }
    }

    @Test
    @DisplayName("never split across pages: 23 sideways cards with backs make 3 sheets of fronts, each followed by its backs")
    void neverSplit() throws IOException {
        byte[] pdf = IdCardLayoutPdf.sheets(sideways(), SCHOOL, cards(23), "ID cards");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages()).isEqualTo(6);
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setStartPage(1);
            stripper.setEndPage(1);
            String first = stripper.getText(doc);
            assertThat(first).contains("Pupil 1", "Pupil 10").doesNotContain("Pupil 11");
            stripper.setStartPage(5);
            stripper.setEndPage(5);
            assertThat(stripper.getText(doc)).contains("Pupil 21", "Pupil 23");
        }
    }

    @Test
    @DisplayName("cut marks: eight short lines at each card's corners, on every sheet of every design, Classic too")
    void cutMarks() throws IOException {
        try (PDDocument doc = Loader.loadPDF(IdCardLayoutPdf.sheets(upright(), SCHOOL, cards(9), "ID cards"))) {
            assertThat(lines(doc.getPage(0))).isGreaterThanOrEqualTo(9 * 8);
        }
        IdCardDesignPolicy policy = new IdCardDesignPolicy();
        byte[] classic = IdCardPdf.write(policy.template(IdCardDesignPolicy.DEFAULT), SCHOOL, cards(9));
        try (PDDocument doc = Loader.loadPDF(classic)) {
            assertThat(lines(doc.getPage(0))).isGreaterThanOrEqualTo(9 * 8);
        }
    }

    @Test
    @DisplayName("no photo: the photo's place says Photo, on every design; with a photo it does not")
    void photoBox() throws IOException {
        for (CardLayout layout : List.of(upright(), sideways())) {
            byte[] none = IdCardLayoutPdf.single(layout, SCHOOL, cards(1).getFirst(), IdCardLayoutPdf.Side.FRONT);
            assertThat(text(none)).contains("Photo");
            byte[] photo = IdCardLayoutPdf.single(layout, SCHOOL, new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "1", "O+",
                    IdCardPdfTest.solid(java.awt.Color.ORANGE)), IdCardLayoutPdf.Side.FRONT);
            assertThat(text(photo)).doesNotContain("Photo");
        }
    }

    @Test
    @DisplayName("card-full guard: an upright card with more than four details takes one own line; sideways takes three")
    void cardFull() {
        List<String> five = List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL", "DATE_OF_BIRTH");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options("UPRIGHT", five, List.of("One", "Two"))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("upright card is full");
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options("UPRIGHT", five, List.of("One"))).customLines())
                .containsExactly("One");
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options("UPRIGHT", five.subList(0, 4), List.of("One", "Two", "Three"))).customLines()).hasSize(3);
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options("SIDEWAYS", five, List.of("One", "Two", "Three")))
                .customLines()).hasSize(3);
        IdCardStyleOptions onPicture = new IdCardStyleOptions("SIDEWAYS", null, null, null, null, "PICTURE", null, five,
                List.of("One", "Two"), null, null, null, null, null, null, null, null, null, false, null, null);
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, onPicture))
                .as("a picture card is upright").hasMessageContaining("upright card is full");
    }

    @Test
    @DisplayName("student cards on the sheet never get a QR code or barcode")
    void noCodes() {
        List<CardLayout.Layer> all = new ArrayList<>(upright().front());
        all.addAll(upright().back());
        all.addAll(sideways().front());
        all.addAll(sideways().back());
        assertThat(all).noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
    }

    private static int lines(PDPage page) throws IOException {
        int count = 0;
        for (Object token : new PDFStreamParser(page).parse()) {
            if (token instanceof Operator op && "l".equals(op.getName())) {
                count++;
            }
        }
        return count;
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }
}

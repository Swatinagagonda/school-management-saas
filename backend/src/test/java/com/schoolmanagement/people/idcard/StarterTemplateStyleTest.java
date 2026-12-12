package com.schoolmanagement.people.idcard;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A card made from one of the twenty templates is edited with the same options as a ready-made design (owner,
 * 2026-12-12: "readymade inside has what editing option is there keep for all templates").
 */
@DisplayName("Card styles: a card made from a template")
class StarterTemplateStyleTest {

    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School", null, null, null,
            null, "2026-2027", null);

    private static IdCardStyleOptions fromTemplate(String base, String shape, Boolean back, List<String> details) {
        return new IdCardStyleOptions("UPRIGHT", "#7A1F2B", "#F2B705", null, null, null, null, details, null, shape,
                null, null, null, null, null, null, null, null, back, null, null, null, null, null, base);
    }

    @Test
    @DisplayName("a template id is a valid base; the style keeps it")
    void templateIsABase() {
        IdCardStyleOptions checked = IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                fromTemplate("T02", null, false, List.of("ROLL_NUMBER")));
        assertThat(checked.base()).isEqualTo("T02");
    }

    @Test
    @DisplayName("it is drawn in the style's colours, details, photo shape and back side, and passes the designer's checks")
    void ownChoices() throws Exception {
        IdCardStyleOptions o = IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                fromTemplate("T02", "ROUND", true, List.of("ROLL_NUMBER", "BLOOD_GROUP")));
        CardLayout layout = IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT,
                StarterTemplates.layout("T02", BuiltInDesigns.Kind.STUDENT, o));

        assertThat(layout.front()).anyMatch(l -> "#7A1F2B".equalsIgnoreCase(l.fill()));
        assertThat(layout.front()).anyMatch(l -> "#F2B705".equalsIgnoreCase(l.fill()));
        assertThat(layout.front()).anyMatch(l -> l.field() == CardLayout.Field.BLOOD_GROUP);
        assertThat(layout.front()).anyMatch(l -> l.field() == CardLayout.Field.ROLL_NUMBER);
        assertThat(layout.front()).filteredOn(l -> l.type() == CardLayout.Type.PHOTO)
                .isNotEmpty().allMatch(l -> "CIRCLE".equals(l.shape()));
        assertThat(layout.front()).noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
        assertThat(layout.back()).isNotEmpty();

        byte[] pdf = IdCardLayoutPdf.single(layout, SCHOOL, new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "1", "O+", null),
                IdCardLayoutPdf.Side.FRONT);
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(document)).contains("Asha Rao").contains("O+");
        }
    }

    @Test
    @DisplayName("no back side chosen: the card has only a front; a square photo stays square")
    void noBack() {
        IdCardStyleOptions o = IdCardStylePolicy.check(BuiltInDesigns.Kind.STAFF,
                fromTemplate("T05", "SQUARE", false, List.of("EMPLOYEE_ID")));
        CardLayout layout = IdCardStylePolicy.free(BuiltInDesigns.Kind.STAFF,
                StarterTemplates.layout("T05", BuiltInDesigns.Kind.STAFF, o));
        assertThat(layout.back()).isNullOrEmpty();
        assertThat(layout.front()).filteredOn(l -> l.type() == CardLayout.Type.PHOTO)
                .isNotEmpty().noneMatch(l -> "CIRCLE".equals(l.shape()));
        assertThat(layout.front()).anyMatch(l -> l.field() == CardLayout.Field.EMPLOYEE_ID);
    }
}

package com.schoolmanagement.people.idcard;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The twenty ready templates for the free designer (owner, 2026-12-11: "keep some 20 templates"). */
@DisplayName("Card templates for the free designer")
class StarterTemplatesTest {

    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School", null, null, null,
            null, "2026-2027", null);

    @Test
    @DisplayName("twenty templates, twelve standing and eight lying flat, each with its own id and name")
    void twenty() {
        assertThat(StarterTemplates.ALL).hasSize(20);
        assertThat(StarterTemplates.ALL.stream().filter(StarterTemplates.Template::sideways)).hasSize(8);
        assertThat(StarterTemplates.ALL.stream().map(StarterTemplates.Template::id).distinct()).hasSize(20);
        assertThat(StarterTemplates.ALL.stream().map(StarterTemplates.Template::name).distinct()).hasSize(20);
    }

    @Test
    @DisplayName("every template passes the designer's checks for student and staff cards, and prints with the name on it")
    void everyOnePrints() throws Exception {
        for (StarterTemplates.Template t : StarterTemplates.ALL) {
            for (BuiltInDesigns.Kind kind : BuiltInDesigns.Kind.values()) {
                CardLayout layout = IdCardStylePolicy.free(kind, StarterTemplates.layout(t.id(), kind, "#7A1F2B"));
                assertThat(layout.portrait()).as(t.name()).isEqualTo(!t.sideways());
                boolean hasQr = layout.front().stream().anyMatch(l -> l.type() == CardLayout.Type.QR);
                if (kind == BuiltInDesigns.Kind.STUDENT) {
                    assertThat(hasQr).as(t.name() + ": no QR on a student's card").isFalse();
                }
                assertThat(layout.front().stream().map(CardLayout.Layer::id).distinct().count())
                        .as(t.name() + ": every item its own id").isEqualTo(layout.front().size());
                IdCardPdf.Card card = kind == BuiltInDesigns.Kind.STAFF
                        ? new IdCardPdf.Card("Meena Rao", "Teacher", Map.of(IdCardTemplate.Field.EMPLOYEE_ID, "E-12"), null, true, "QR-1")
                        : new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "1", "O+", null);
                byte[] pdf = IdCardLayoutPdf.single(layout, SCHOOL, card, IdCardLayoutPdf.Side.FRONT);
                try (PDDocument document = Loader.loadPDF(pdf)) {
                    assertThat(new PDFTextStripper().getText(document)).as(t.name()).contains(card.name());
                }
            }
        }
    }
}

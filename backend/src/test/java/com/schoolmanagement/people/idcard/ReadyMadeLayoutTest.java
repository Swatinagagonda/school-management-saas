package com.schoolmanagement.people.idcard;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The ready-made designs open in the same designer as the templates (owner, 2026-12-12: "make same as template"):
 * Classic drawn item by item; every item with an id that is the same each time it is drawn.
 */
@DisplayName("Ready-made designs laid out item by item")
class ReadyMadeLayoutTest {

    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School", null, null, null,
            null, "2026-2027", null);

    @Test
    @DisplayName("Classic, item by item: passes the designer's checks and prints its title, details with colons and the principal")
    void classic() throws Exception {
        for (BuiltInDesigns.Kind kind : BuiltInDesigns.Kind.values()) {
            CardLayout layout = IdCardStylePolicy.free(kind, ClassicLayout.layout(kind, IdCardTemplate.CLASSIC, null));
            boolean staff = kind == BuiltInDesigns.Kind.STAFF;
            assertThat(layout.portrait()).isTrue();
            assertThat(layout.back()).as("Classic never has a back").isNull();
            assertThat(layout.front().stream().anyMatch(l -> l.type() == CardLayout.Type.QR)).isEqualTo(staff);
            assertThat(layout.front().stream().map(CardLayout.Layer::id).distinct().count()).isEqualTo(layout.front().size());
            IdCardPdf.Card card = staff
                    ? new IdCardPdf.Card("Staff Name", "Teacher", Map.of(IdCardTemplate.Field.EMPLOYEE_ID, "E-12"), null, true, "QR-1")
                    : new IdCardPdf.Card("Student Name", "Grade 5 – A", "12", "B+", null);
            byte[] pdf = IdCardLayoutPdf.single(layout, SCHOOL, card, IdCardLayoutPdf.Side.FRONT);
            try (PDDocument document = Loader.loadPDF(pdf)) {
                String text = new PDFTextStripper().getText(document);
                assertThat(text).contains(card.name(), "Principal", ":");
                if (staff) {
                    assertThat(text).contains("STAFF", "E-12");
                } else {
                    assertThat(text).contains("IDENTITY CARD", "CLASS & SEC", "Grade 5");
                }
            }
        }
    }

    @Test
    @DisplayName("Classic in the school's own second colour: the first curve takes it")
    void classicSecondColour() {
        CardLayout layout = ClassicLayout.layout(BuiltInDesigns.Kind.STUDENT, IdCardTemplate.CLASSIC, "#B91C1C");
        assertThat(layout.front()).anyMatch(l -> "First curve".equals(l.name()) && "#B91C1C".equals(l.fill()));
    }

    @Test
    @DisplayName("ids from the names, the same every time it is drawn, each once")
    void stableIds() {
        BuiltInDesigns.Style style = new BuiltInDesigns.Style("#0D2B54", "#F2B705", false,
                List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP"), true);
        CardLayout one = IdCardService.stableIds(BuiltInDesigns.upright(BuiltInDesigns.Kind.STUDENT, style));
        CardLayout two = IdCardService.stableIds(BuiltInDesigns.upright(BuiltInDesigns.Kind.STUDENT, style));
        assertThat(one.front().stream().map(CardLayout.Layer::id).toList())
                .isEqualTo(two.front().stream().map(CardLayout.Layer::id).toList())
                .doesNotHaveDuplicates()
                .contains("Band", "Photo", "Name");
        assertThat(one.back().stream().map(CardLayout.Layer::id).toList())
                .isEqualTo(two.back().stream().map(CardLayout.Layer::id).toList());
    }

    @Test
    @DisplayName("every template with fixed ids still passes the designer's checks; a date of birth reads as words")
    void templatesWithFixedIds() {
        IdCardStyleOptions withBirth = new IdCardStyleOptions("UPRIGHT", "#1F4E3D", "#A3C93A", null, null, null, null,
                List.of("ROLL_NUMBER", "BLOOD_GROUP", "DATE_OF_BIRTH"), null, null, null, null, null, null, null, null,
                null, null, false, null, null, null, null, null, "T03");
        for (StarterTemplates.Template t : StarterTemplates.ALL) {
            CardLayout layout = IdCardService.stableIds(StarterTemplates.layout(t.id(), BuiltInDesigns.Kind.STUDENT, withBirth));
            IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT, layout);
            assertThat(layout.front().stream().map(CardLayout.Layer::id).distinct().count()).as(t.name()).isEqualTo(layout.front().size());
            assertThat(layout.front().stream().map(l -> String.valueOf(l.text()))).as(t.name()).noneMatch(x -> x.contains("_"));
            assertThat(IdCardService.stableIds(StarterTemplates.layout(t.id(), BuiltInDesigns.Kind.STUDENT, withBirth)).front()
                    .stream().map(CardLayout.Layer::id).toList()).as(t.name())
                    .isEqualTo(layout.front().stream().map(CardLayout.Layer::id).toList());
        }
    }
}

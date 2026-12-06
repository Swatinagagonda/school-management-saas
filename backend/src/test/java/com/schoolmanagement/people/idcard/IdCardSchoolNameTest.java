package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Chosen;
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

/** The school name on its own line, larger (owner, 2026-12-06): a choice for upright cards, beside the logo unless chosen. */
class IdCardSchoolNameTest {

    private static final String LONG = "Sri Venkateshwara Higher Primary and High School of Mysuru";
    private static final List<String> FIELDS = List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL");
    private final IdCardDesignPolicy policy = new IdCardDesignPolicy();

    private static Chosen upright(String name) {
        return new Chosen("#0D2B54", "HEADER_RIGHT", FIELDS, null, "MODERN_UPRIGHT", "MODERN_UPRIGHT", null, null,
                false, false, null, null, null, null, name, name);
    }

    private static CardLayout.Layer one(List<CardLayout.Layer> layers, String name) {
        return layers.stream().filter(l -> name.equals(l.name())).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("beside the logo unless chosen: the same card as before")
    void besideByDefault() {
        CardLayout before = policy.layout(new Chosen("#0D2B54", "HEADER_RIGHT", FIELDS, null, "MODERN_UPRIGHT",
                "MODERN_UPRIGHT", null, null, false, false), BuiltInDesigns.Kind.STUDENT);
        CardLayout beside = policy.layout(upright("BESIDE"), BuiltInDesigns.Kind.STUDENT);
        assertThat(beside.front()).extracting(CardLayout.Layer::name, CardLayout.Layer::x, CardLayout.Layer::y, CardLayout.Layer::w)
                .isEqualTo(before.front().stream().map(l -> org.assertj.core.groups.Tuple.tuple(l.name(), l.x(), l.y(), l.w())).toList());
        assertThat(one(beside.front(), "School name").w()).isLessThan(beside.widthMm() - 10);
    }

    @Test
    @DisplayName("on its own line: the full width, centred, room for two lines, the logo centred above; all inside the band")
    void ownLine() {
        CardLayout card = policy.layout(upright("OWN_LINE"), BuiltInDesigns.Kind.STUDENT);
        CardLayout.Layer name = one(card.front(), "School name");
        assertThat(name.x()).isEqualTo(3);
        assertThat(name.w()).isEqualTo(card.widthMm() - 6);
        assertThat(name.align()).isEqualTo("CENTER");
        assertThat(name.h()).as("two lines of 8.5 pt").isGreaterThanOrEqualTo(7.2);
        CardLayout.Layer logo = one(card.front(), "Logo");
        assertThat(logo.x() + logo.w() / 2).isCloseTo(card.widthMm() / 2, org.assertj.core.data.Offset.offset(0.01));
        for (String part : List.of("Logo", "School name", "Card title", "Session")) {
            CardLayout.Layer l = one(card.front(), part);
            assertThat(l.y() + l.h()).as(part + " inside the band").isLessThanOrEqualTo(23);
        }
        assertThat(one(card.front(), "Photo").y()).as("the photo stays where it was").isEqualTo(27);
    }

    @Test
    @DisplayName("a long school name prints in full on its own line")
    void longNameInFull() throws IOException {
        CardLayout card = policy.layout(upright("OWN_LINE"), BuiltInDesigns.Kind.STUDENT);
        IdCardPdf.School school = new IdCardPdf.School(LONG, null, null, null, null, "2026-27", null);
        byte[] pdf = IdCardLayoutPdf.single(card, school, new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "1", "O+", null),
                IdCardLayoutPdf.Side.FRONT);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            String text = new PDFTextStripper().getText(doc).replaceAll("\\s+", " ");
            assertThat(text).contains(LONG).doesNotContain("…");
        }
    }

    @Test
    @DisplayName("saved styles too: upright on its own line; sideways is unchanged; on the own picture with its name shown")
    void styles() {
        IdCardStyleOptions own = new IdCardStyleOptions("UPRIGHT", null, null, null, null, null, null, FIELDS, null, null,
                null, null, null, null, null, null, null, null, false, null, null, null, null, "OWN_LINE");
        assertThat(one(IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, own).front(), "School name").align()).isEqualTo("CENTER");
        IdCardStyleOptions sideways = new IdCardStyleOptions("SIDEWAYS", null, null, null, null, null, null, FIELDS, null,
                null, null, null, null, null, null, null, null, null, false, null, null, null, null, "OWN_LINE");
        assertThat(one(IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, sideways).front(), "School name").align()).isEqualTo("LEFT");
        IdCardStyleOptions picture = new IdCardStyleOptions("UPRIGHT", null, null, null, null, "PICTURE", null, FIELDS, null,
                null, null, null, null, null, null, null, null, null, false, null, null, true, null, "OWN_LINE");
        CardLayout onPicture = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, picture);
        assertThat(one(onPicture.front(), "School name").w()).isEqualTo(onPicture.widthMm() - 6);
        assertThat(onPicture.front()).noneMatch(l -> "Band".equals(l.name()));
    }

    @Test
    @DisplayName("only beside or own line, on the Design page and in a style; a student card still never has a code")
    void checked() {
        assertThatThrownBy(() -> policy.check(null, upright("ABOVE"))).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("school name");
        assertThat(policy.check(null, upright("OWN_LINE")).schoolName()).isEqualTo("OWN_LINE");
        IdCardStyleOptions odd = new IdCardStyleOptions("UPRIGHT", null, null, null, null, null, null, FIELDS, null, null,
                null, null, null, null, null, null, null, null, false, null, null, null, null, "ABOVE");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, odd)).isInstanceOf(BusinessRuleException.class);
        CardLayout card = policy.layout(new Chosen("#0D2B54", "HEADER_RIGHT", FIELDS, null, "MODERN_UPRIGHT",
                "MODERN_UPRIGHT", null, null, true, true, null, null, null, null, "OWN_LINE", "OWN_LINE"), BuiltInDesigns.Kind.STUDENT);
        List<CardLayout.Layer> all = new ArrayList<>(card.front());
        all.addAll(card.back());
        assertThat(all).noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
    }
}

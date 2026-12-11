package com.schoolmanagement.people.idcard;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The school's name and logo on its own card picture (owner, 2026-12-06): a choice on saved styles, off by default. */
class IdCardPictureHeaderTest {

    private static IdCardStyleOptions options(String background, Boolean header, String logo) {
        return new IdCardStyleOptions("UPRIGHT", "#7A1F2B", "#F3C9A5", null, null, background, null,
                List.of("CLASS_SECTION", "BLOOD_GROUP"), null, null, null, null, null, logo, null, null, null, null,
                true, null, null, header);
    }

    private static CardLayout.Layer one(List<CardLayout.Layer> layers, String name) {
        return layers.stream().filter(l -> name.equals(l.name())).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("off unless chosen: a picture style prints as before, with no band, name or logo on the front")
    void offByDefault() {
        CardLayout before = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options("PICTURE", null, null));
        assertThat(before.front()).noneMatch(l -> "School name".equals(l.name()) || l.type() == CardLayout.Type.LOGO);
        CardLayout off = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options("PICTURE", false, null));
        assertThat(off.front()).extracting(CardLayout.Layer::name).isEqualTo(before.front().stream().map(CardLayout.Layer::name).toList());
    }

    @Test
    @DisplayName("the school name's colour can be chosen for a light picture (owner, 2026-12-11); a wrong code is refused")
    void ownColour() {
        IdCardStyleOptions maroon = new IdCardStyleOptions("UPRIGHT", "#7A1F2B", "#F3C9A5", null, null, "PICTURE", null,
                List.of("CLASS_SECTION"), null, null, null, null, null, null, null, null, null, null, true, null, null,
                true, null, null, "OWN_PICTURE", "#7A1F2B");
        CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, maroon));
        for (String name : List.of("School name", "Card title", "Session")) {
            assertThat(one(card.front(), name).color()).as(name + " in the chosen colour").isEqualTo("#7A1F2B");
        }
        IdCardStyleOptions wrong = new IdCardStyleOptions("UPRIGHT", "#7A1F2B", null, null, null, "PICTURE", null,
                List.of("CLASS_SECTION"), null, null, null, null, null, null, null, null, null, null, false, null, null,
                true, null, null, null, "maroon");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, wrong))
                .isInstanceOf(com.schoolmanagement.common.error.BusinessRuleException.class).hasMessageContaining("school name colour");
    }

    @Test
    @DisplayName("chosen: the logo, the school's name, the title and the session in white on the picture; no band covers its design")
    void chosen() {
        CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options("PICTURE", true, null));
        List<CardLayout.Layer> front = card.front();
        assertThat(front.getFirst().type()).as("the picture stays at the back").isEqualTo(CardLayout.Type.PICTURE);
        assertThat(front).as("nothing drawn over the picture's own design").noneMatch(l -> l.type() == CardLayout.Type.RECT
                && l.y() < 18 && l.w() > card.widthMm() / 2);
        assertThat(one(front, "School name").field()).isEqualTo(CardLayout.Field.SCHOOL_NAME);
        for (String name : List.of("School name", "Card title", "Session")) {
            assertThat(one(front, name).color()).as(name + " in white").isEqualTo("#FFFFFF");
        }
        assertThat(one(front, "Card title").text()).isEqualTo("STUDENT IDENTITY CARD");
        assertThat(one(front, "Logo").x()).as("logo on the right by default").isGreaterThan(card.widthMm() / 2);
        CardLayout.Layer photo = front.stream().filter(l -> l.type() == CardLayout.Type.PHOTO).findFirst().orElseThrow();
        for (String name : List.of("School name", "Card title", "Logo", "Session")) {
            CardLayout.Layer l = one(front, name);
            assertThat(l.y() + l.h()).as(name + " within the top 18 mm, above the photo").isLessThanOrEqualTo(18.01)
                    .isLessThanOrEqualTo(photo.y());
        }
        assertThat(front.indexOf(one(front, "School name"))).as("under the photo, name and details").isLessThan(front.indexOf(photo));
    }

    @Test
    @DisplayName("the logo goes left when chosen; staff cards say STAFF IDENTITY CARD")
    void logoLeftAndStaff() {
        CardLayout staff = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STAFF, options("PICTURE", true, "LEFT"));
        assertThat(one(staff.front(), "Logo").x()).isLessThan(staff.widthMm() / 2);
        assertThat(one(staff.front(), "Card title").text()).isEqualTo("STAFF IDENTITY CARD");
    }

    @Test
    @DisplayName("only on the picture background; kept when the style is checked and saved")
    void onlyOnPictureAndKept() {
        CardLayout plain = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options("PLAIN", true, null));
        assertThat(plain.front().stream().filter(l -> "School name".equals(l.name())).count()).as("the plain look's own name only").isEqualTo(1);
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options("PICTURE", true, null)).pictureHeader()).isTrue();
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options("PICTURE", null, null)).pictureHeader()).isFalse();
    }

    @Test
    @DisplayName("printed: the school's name and the title are on the card; a student card has no QR code or barcode")
    void printed() throws IOException {
        CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options("PICTURE", true, null));
        IdCardPdf.School school = new IdCardPdf.School("Greenfield Public School", null, null, null, null, "2026-2027", null);
        byte[] pdf = IdCardLayoutPdf.single(card, school, new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", null),
                IdCardLayoutPdf.Side.FRONT);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("Greenfield Public School", "STUDENT IDENTITY CARD", "Asha Rao");
        }
        List<CardLayout.Layer> all = new ArrayList<>(card.front());
        all.addAll(card.back());
        assertThat(all).noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
    }
}

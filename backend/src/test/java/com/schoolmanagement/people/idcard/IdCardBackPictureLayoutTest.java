package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A saved style's back on the school's own back picture (owner, 2026-12-06): how it is laid out. */
class IdCardBackPictureLayoutTest {

    private static IdCardStyleOptions options(String orientation, String backBackground, List<String> parts, String text,
                                              String background) {
        return new IdCardStyleOptions(orientation, "#0D2B54", null, text, background, null, null, List.of("CLASS_SECTION"),
                null, null, null, null, null, null, null, null, null, null, true, parts, List.of("Valid with the stamp"),
                null, backBackground);
    }

    private static List<CardLayout.Layer> back(BuiltInDesigns.Kind kind, IdCardStyleOptions o) {
        return IdCardStyleRenderer.layout(kind, o).back();
    }

    @Test
    @DisplayName("plain unless chosen: a style saved before prints its back exactly as it did")
    void plainByDefault() {
        List<CardLayout.Layer> before = back(BuiltInDesigns.Kind.STUDENT, options("UPRIGHT", null, null, null, null));
        assertThat(before).noneMatch(l -> l.type() == CardLayout.Type.BACK_PICTURE || "Back box".equals(l.name()));
        assertThat(before).anyMatch(l -> "Band".equals(l.name()));
    }

    @Test
    @DisplayName("on the picture: it fills the back first; our band and foot are left off; every word sits inside one white box")
    void onThePicture() {
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT,
                    options(orientation, "PICTURE", null, null, null));
            List<CardLayout.Layer> back = card.back();
            CardLayout.Layer picture = back.getFirst();
            assertThat(picture.type()).isEqualTo(CardLayout.Type.BACK_PICTURE);
            assertThat(picture.w()).isEqualTo(card.widthMm());
            assertThat(picture.h()).isEqualTo(card.heightMm());
            assertThat(back).noneMatch(l -> "Band".equals(l.name()) || "Foot".equals(l.name()));
            CardLayout.Layer box = back.stream().filter(l -> "Back box".equals(l.name())).findFirst().orElseThrow();
            assertThat(box.fill()).isEqualTo("#FFFFFF");
            assertThat(back.indexOf(box)).isEqualTo(1);
            for (CardLayout.Layer l : back.subList(2, back.size())) {
                assertThat(l.x()).as(orientation + " " + l.name()).isGreaterThanOrEqualTo(box.x() - 0.01);
                assertThat(l.y()).as(orientation + " " + l.name()).isGreaterThanOrEqualTo(box.y() - 0.01);
                assertThat(l.x() + l.w()).as(orientation + " " + l.name()).isLessThanOrEqualTo(box.x() + box.w() + 0.01);
                assertThat(l.y() + l.h()).as(orientation + " " + l.name()).isLessThanOrEqualTo(box.y() + box.h() + 0.01);
            }
            assertThat(back.stream().filter(l -> "Heading".equals(l.name())).findFirst().orElseThrow().color())
                    .as("the heading reads on the white box").isEqualTo("#111827");
        }
    }

    @Test
    @DisplayName("a staff back keeps its QR code on a white square; a student back never has a code, whatever is chosen")
    void codes() {
        List<List<String>> choices = List.of(List.of(), List.of("RETURN_ADDRESS"), List.of("PHONE", "SIGNATURE_LINE"),
                List.of("RULES", "RETURN_ADDRESS", "PHONE", "SIGNATURE_LINE"));
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            for (List<String> parts : choices) {
                assertThat(back(BuiltInDesigns.Kind.STUDENT, options(orientation, "PICTURE", parts, null, null)))
                        .noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE
                                || "QR box".equals(l.name()));
                List<CardLayout.Layer> staff = back(BuiltInDesigns.Kind.STAFF, options(orientation, "PICTURE", parts, null, null));
                CardLayout.Layer qr = staff.stream().filter(l -> l.type() == CardLayout.Type.QR).findFirst().orElseThrow();
                CardLayout.Layer square = staff.stream().filter(l -> "QR box".equals(l.name())).findFirst().orElseThrow();
                assertThat(square.fill()).isEqualTo("#FFFFFF");
                assertThat(staff.indexOf(square)).isLessThan(staff.indexOf(qr));
                assertThat(square.x()).isLessThan(qr.x());
                assertThat(square.x() + square.w()).isGreaterThan(qr.x() + qr.w());
            }
        }
    }

    @Test
    @DisplayName("light writing on a dark card: the white box takes the card colour, so the words still read")
    void lightWriting() {
        List<CardLayout.Layer> back = back(BuiltInDesigns.Kind.STUDENT, options("UPRIGHT", "PICTURE", null, "#FFFFFF", "#102030"));
        assertThat(back.stream().filter(l -> "Back box".equals(l.name())).findFirst().orElseThrow().fill()).isEqualTo("#102030");
        assertThat(back.stream().filter(l -> "Heading".equals(l.name())).findFirst().orElseThrow().color()).isEqualTo("#FFFFFF");
    }

    @Test
    @DisplayName("only plain or picture; kept when the style is checked and saved")
    void checked() {
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options(null, "PICTURE", null, null, null)).backBackground())
                .isEqualTo("PICTURE");
        assertThat(IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options(null, null, null, null, null)).backBackground())
                .isEqualTo("PLAIN");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT, options(null, "GLITTER", null, null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }
}

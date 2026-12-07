package com.schoolmanagement.people.idcard;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The style editor's Photo and logo tab (step 6, 2026-12-05): photo size, position and border; logo size; signature. */
class IdCardStylePhotoTest {

    private static IdCardStyleOptions options(String orientation, String background, String photoSize, String position,
                                              boolean photoBorder, String logoSize, boolean signature, List<String> lines) {
        return new IdCardStyleOptions(orientation, "#0D2B54", null, null, null, background, null,
                List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL"), lines, null, photoSize, position,
                photoBorder, null, logoSize, signature, null, null, true, null, null);
    }

    private static CardLayout card(IdCardStyleOptions options) {
        return IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options);
    }

    private static CardLayout.Layer one(List<CardLayout.Layer> layers, String name) {
        return layers.stream().filter(l -> name.equals(l.name())).findFirst().orElseThrow();
    }

    private static boolean overlap(CardLayout.Layer a, CardLayout.Layer b) {
        return a.x() < b.x() + b.w() - 0.01 && b.x() < a.x() + a.w() - 0.01
                && a.y() < b.y() + b.h() - 0.01 && b.y() < a.y() + a.h() - 0.01;
    }

    @Test
    @DisplayName("small and large photos stay centred on their place; a large one never runs into the name")
    void photoSize() {
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            for (String background : List.of("PLAIN", "PICTURE")) {
                CardLayout.Layer medium = one(card(options(orientation, background, "MEDIUM", null, false, null, false,
                        null)).front(), "Photo");
                CardLayout.Layer small = one(card(options(orientation, background, "SMALL", null, false, null, false,
                        null)).front(), "Photo");
                CardLayout large = card(options(orientation, background, "LARGE", null, false, null, false, null));
                CardLayout.Layer big = one(large.front(), "Photo");
                assertThat(small.h()).isLessThan(medium.h());
                assertThat(big.h()).isGreaterThan(medium.h());
                assertThat(small.y() + small.h() / 2).isCloseTo(medium.y() + medium.h() / 2,
                        org.assertj.core.data.Offset.offset(0.01));
                assertThat(overlap(big, one(large.front(), "Name"))).as(orientation + " " + background).isFalse();
                assertThat(big.y()).as("below the band").isGreaterThan(14);
            }
        }
    }

    @Test
    @DisplayName("upright: the photo goes left, centre or right; sideways: left or right, the name and details moving across")
    void photoPosition() {
        double w = CardLayout.SHORT;
        assertThat(one(card(options("UPRIGHT", null, null, "LEFT", false, null, false, null)).front(), "Photo").x())
                .isEqualTo(4);
        CardLayout.Layer right = one(card(options("UPRIGHT", null, null, "RIGHT", false, null, false, null)).front(), "Photo");
        assertThat(right.x() + right.w()).isCloseTo(w - 4, org.assertj.core.data.Offset.offset(0.01));

        CardLayout sideways = card(options("SIDEWAYS", null, null, "RIGHT", false, null, false, null));
        CardLayout.Layer photo = one(sideways.front(), "Photo");
        assertThat(photo.x()).as("on the right").isGreaterThan(sideways.widthMm() / 2);
        assertThat(one(sideways.front(), "Name").x()).as("the name on the left").isLessThan(photo.x());
        assertThat(sideways.front()).filteredOn(l -> l.y() >= photo.y() && l != photo && !"Foot".equals(l.name()))
                .as("nothing on the photo").noneMatch(l -> overlap(l, photo));
    }

    @Test
    @DisplayName("a bold photo border in the main colour when chosen; the usual thin line otherwise")
    void photoBorder() {
        CardLayout.Layer plain = one(card(options(null, null, null, null, false, null, false, null)).front(), "Photo");
        CardLayout.Layer bold = one(card(options(null, null, null, null, true, null, false, null)).front(), "Photo");
        assertThat(plain.strokeWidth()).isEqualTo(0.4);
        assertThat(bold.strokeWidth()).isEqualTo(0.9);
        assertThat(bold.stroke()).isEqualTo("#0D2B54");
    }

    @Test
    @DisplayName("the logo is smaller or larger on both sides, about its own centre")
    void logoSize() {
        CardLayout medium = card(options(null, null, null, null, false, "MEDIUM", false, null));
        CardLayout large = card(options(null, null, null, null, false, "LARGE", false, null));
        CardLayout small = card(options(null, null, null, null, false, "SMALL", false, null));
        assertThat(one(large.front(), "Logo").w()).isGreaterThan(one(medium.front(), "Logo").w());
        assertThat(one(small.front(), "Logo").w()).isLessThan(one(medium.front(), "Logo").w());
        assertThat(one(large.back(), "Logo").w()).isGreaterThan(one(medium.back(), "Logo").w());
        CardLayout.Layer m = one(medium.front(), "Logo");
        CardLayout.Layer l = one(large.front(), "Logo");
        assertThat(l.x() + l.w() / 2).isCloseTo(m.x() + m.w() / 2, org.assertj.core.data.Offset.offset(0.01));
        assertThat(l.y()).as("still inside the band").isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("the signature on the front: above the foot, beside the own lines, overlapping nothing; off unless chosen")
    void frontSignature() {
        assertThat(card(options(null, null, null, null, false, null, false, null)).front())
                .noneMatch(l -> l.type() == CardLayout.Type.SIGNATURE);
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            CardLayout card = card(options(orientation, "PLAIN", null, null, false, null, true,
                    List.of("Learn, lead, serve", "Call 080 2345 6789")));
            CardLayout.Layer sign = one(card.front(), "Front signature");
            assertThat(sign.type()).isEqualTo(CardLayout.Type.SIGNATURE);
            assertThat(one(card.front(), "Front signature caption").text()).isEqualTo("Principal");
            assertThat(sign.y() + 7.5).isLessThanOrEqualTo(one(card.front(), "Foot").y() + 0.01);
            assertThat(card.front()).filteredOn(l -> l.type() == CardLayout.Type.TEXT || l.type() == CardLayout.Type.FIELD
                            || l.type() == CardLayout.Type.PHOTO)
                    .as(orientation).noneMatch(l -> l != sign && overlap(l, sign));
        }
    }

    @Test
    @DisplayName("a student card with every photo and logo choice still has no QR code or barcode")
    void noCodeOnStudentCards() {
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            for (String position : List.of("LEFT", "CENTRE", "RIGHT")) {
                CardLayout card = card(options(orientation, "PLAIN", "LARGE", position, true, "LARGE", true,
                        List.of("Motto")));
                List<CardLayout.Layer> all = new ArrayList<>(card.front());
                all.addAll(card.back());
                assertThat(all).noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
            }
        }
    }

    @Test
    @DisplayName("audit fix 1: sideways with a round photo on the right, the name moves left too and never runs under the photo")
    void roundPhotoOnTheRight() {
        for (String shape : List.of("ROUND", "ROUNDED", "SQUARE")) {
            IdCardStyleOptions o = new IdCardStyleOptions("SIDEWAYS", "#0D2B54", null, null, null, null, null,
                    List.of("CLASS_SECTION", "ROLL_NUMBER"), null, shape, "LARGE", "RIGHT", null, null, null, null, null,
                    null, false, null, null);
            CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, o);
            CardLayout.Layer photo = one(card.front(), "Photo");
            CardLayout.Layer name = one(card.front(), "Name");
            assertThat(name.x()).as(shape + ": the name on the left").isLessThan(photo.x());
            assertThat(name.x() + name.w()).as(shape + ": the name ends before the photo").isLessThanOrEqualTo(photo.x() + 0.01);
            assertThat(card.front()).filteredOn(l -> l.y() >= 15 && l != photo && !"Foot".equals(l.name()))
                    .as(shape + ": nothing under the band runs into the photo").noneMatch(l -> overlap(l, photo));
            assertThat(one(card.front(), "School name").x()).as(shape + ": the band stays as it is").isLessThan(card.widthMm() / 2);
        }
    }
}

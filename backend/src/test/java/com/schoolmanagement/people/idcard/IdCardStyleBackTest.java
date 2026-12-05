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

/** The style editor's Back side tab (step 7, 2026-12-05): the back's parts in order, own lines, a staff QR only. */
class IdCardStyleBackTest {

    private static final List<String> PARTS = List.of("RETURN_ADDRESS", "PHONE", "SIGNATURE_LINE", "RULES");

    private static IdCardStyleOptions options(String orientation, String background, List<String> parts,
                                              List<String> lines, String text, String backgroundColour) {
        return new IdCardStyleOptions(orientation, "#0D2B54", null, text, backgroundColour, background, null,
                List.of("CLASS_SECTION"), null, null, null, null, null, null, null, null, null, null, true, parts,
                lines);
    }

    private static List<CardLayout.Layer> back(BuiltInDesigns.Kind kind, IdCardStyleOptions options) {
        return IdCardStyleRenderer.layout(kind, options).back();
    }

    private static CardLayout.Layer one(List<CardLayout.Layer> layers, String name) {
        return layers.stream().filter(l -> name.equals(l.name())).findFirst().orElseThrow();
    }

    /** Every non-empty choice of the back's parts, in every order. */
    private static List<List<String>> everyChoice() {
        List<List<String>> all = new ArrayList<>();
        permute(new ArrayList<>(), new ArrayList<>(PARTS), all);
        return all;
    }

    private static void permute(List<String> chosen, List<String> left, List<List<String>> all) {
        if (!chosen.isEmpty()) {
            all.add(List.copyOf(chosen));
        }
        for (String part : left) {
            List<String> next = new ArrayList<>(chosen);
            next.add(part);
            List<String> rest = new ArrayList<>(left);
            rest.remove(part);
            permute(next, rest, all);
        }
    }

    @Test
    @DisplayName("a student card's back never has a QR code or barcode, whatever parts, order, lines, shape or background")
    void noCodeOnStudentBacks() {
        List<List<String>> choices = everyChoice();
        assertThat(choices).hasSize(64);
        for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
            for (String background : List.of("PLAIN", "GRADIENT", "PICTURE")) {
                for (List<String> parts : choices) {
                    IdCardStyleOptions options = options(orientation, background, parts, List.of("One", "Two"), null,
                            null);
                    CardLayout card = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options);
                    List<CardLayout.Layer> all = new ArrayList<>(card.front());
                    all.addAll(card.back());
                    assertThat(all).as(orientation + " " + background + " " + parts)
                            .noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
                    assertThat(back(BuiltInDesigns.Kind.STAFF, options)).as("staff " + parts)
                            .anyMatch(l -> l.type() == CardLayout.Type.QR);
                }
            }
        }
    }

    @Test
    @DisplayName("the parts print in the chosen order; parts left off are not there")
    void order() {
        List<CardLayout.Layer> back = back(BuiltInDesigns.Kind.STUDENT,
                options("UPRIGHT", null, List.of("RULES", "PHONE", "RETURN_ADDRESS"), null, null, null));
        assertThat(one(back, "Rules").y()).isLessThan(one(back, "Phone").y());
        assertThat(one(back, "Phone").y()).isLessThan(one(back, "School name").y());
        assertThat(one(back, "School name").y()).isLessThan(one(back, "Address").y());
        assertThat(back).noneMatch(l -> l.type() == CardLayout.Type.SIGNATURE || "Signature line".equals(l.name()));

        List<CardLayout.Layer> phoneOnly = back(BuiltInDesigns.Kind.STUDENT,
                options("SIDEWAYS", null, List.of("PHONE"), null, null, null));
        assertThat(phoneOnly).noneMatch(l -> "Address".equals(l.name()) || "Rules".equals(l.name()));
        assertThat(one(phoneOnly, "Heading").field()).as("the school's name in the band instead")
                .isEqualTo(CardLayout.Field.SCHOOL_NAME);
    }

    @Test
    @DisplayName("styles saved before step 7 (no parts chosen) keep every part")
    void oldStylesKeepEverything() {
        List<CardLayout.Layer> back = back(BuiltInDesigns.Kind.STUDENT, options("UPRIGHT", null, List.of(), null, null, null));
        for (String name : List.of("School name", "Address", "Phone", "Rules", "Signature line")) {
            assertThat(back).as(name).anyMatch(l -> name.equals(l.name()));
        }
    }

    @Test
    @DisplayName("everything fits: own lines after the parts, nothing running into the signature, the QR code or the foot")
    void fits() {
        for (BuiltInDesigns.Kind kind : BuiltInDesigns.Kind.values()) {
            for (String orientation : List.of("UPRIGHT", "SIDEWAYS")) {
                List<CardLayout.Layer> back = back(kind, options(orientation, null, PARTS,
                        List.of("Valid only with the school stamp", "If found, call the office"), null, null));
                CardLayout.Layer last = one(back, "Back line 2");
                assertThat(last.y()).isGreaterThan(one(back, "Rules").y());
                double foot = one(back, "Foot").y();
                List<CardLayout.Layer> fixed = back.stream().filter(l -> l.type() == CardLayout.Type.QR
                        || l.type() == CardLayout.Type.SIGNATURE || "Principal".equals(l.name())).toList();
                for (CardLayout.Layer l : back) {
                    boolean flows = List.of("School name", "Address", "Phone", "Rules", "Back line 1", "Back line 2")
                            .contains(l.name());
                    if (flows) {
                        assertThat(l.y() + l.h()).as(kind + " " + orientation + " " + l.name()).isLessThanOrEqualTo(foot);
                        assertThat(fixed).as(kind + " " + orientation + " " + l.name()).noneMatch(f -> overlap(f, l));
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("at most two own lines on the back, each at most 60 characters; only the four parts")
    void checked() {
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, null, List.of("a", "b", "c"), null, null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Up to 2 lines");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, null, List.of("x".repeat(61)), null, null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("60 characters");
        assertThatThrownBy(() -> IdCardStylePolicy.check(BuiltInDesigns.Kind.STUDENT,
                options(null, null, List.of("QR_CODE"), null, null, null))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("the back prints its own lines; on a dark card its writing takes the text colour too")
    void printsAndColours() throws IOException {
        IdCardStyleOptions options = options("UPRIGHT", "PLAIN", PARTS, List.of("Valid only with the school stamp"),
                "#FFFFFF", "#102030");
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options);
        assertThat(layout.back()).noneMatch(l -> "#111827".equalsIgnoreCase(l.color()) || "#4B5563".equalsIgnoreCase(l.color()));
        assertThat(one(layout.back(), "Signature line").fill()).isEqualTo("#FFFFFF");
        IdCardPdf.School school = new IdCardPdf.School("Greenfield Public School", "MG Road, Mysuru", "080 1234 5678",
                null, null, null, null);
        byte[] pdf = IdCardLayoutPdf.single(layout, school, new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", null),
                IdCardLayoutPdf.Side.BACK);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(doc)).contains("Valid only with the school stamp",
                    "Greenfield Public School", "080 1234 5678", "IF FOUND, PLEASE RETURN TO");
        }
    }

    private static boolean overlap(CardLayout.Layer a, CardLayout.Layer b) {
        return a.x() < b.x() + b.w() - 0.01 && b.x() < a.x() + a.w() - 0.01
                && a.y() < b.y() + b.h() - 0.01 && b.y() < a.y() + a.h() - 0.01;
    }
}

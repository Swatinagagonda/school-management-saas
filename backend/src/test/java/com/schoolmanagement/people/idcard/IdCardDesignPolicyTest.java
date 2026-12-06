package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Chosen;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What a school may choose for its cards, in the one place that decides it.
 * Set -Did-card.sample=<folder> to also save a card in each ready colour.
 */
@DisplayName("ID card design policy")
class IdCardDesignPolicyTest {

    private final IdCardDesignPolicy policy = new IdCardDesignPolicy();

    @Test
    @DisplayName("eight ready colours, each dark enough for the white writing on the band")
    void readyColours() {
        assertThat(IdCardDesignPolicy.COLOURS).hasSize(8);
        for (var colour : IdCardDesignPolicy.COLOURS) {
            assertThat(IdCardDesignPolicy.contrastWithWhite(colour.hex())).as(colour.name())
                    .isGreaterThanOrEqualTo(IdCardDesignPolicy.MIN_CONTRAST);
        }
    }

    @Test
    @DisplayName("refused, with the reason: a colour too light, not a colour, no logo corner, no detail, a detail a card may not show")
    void refusals() {
        List<String> all = IdCardDesignPolicy.DEFAULT.fields();
        assertThatThrownBy(() -> policy.check(null, new Chosen("#FFEB3B", "HEADER_RIGHT", all)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("too light");
        assertThatThrownBy(() -> policy.check(null, new Chosen("navy", "HEADER_RIGHT", all)))
                .hasMessageContaining("Choose a colour");
        assertThatThrownBy(() -> policy.check(null, new Chosen("#0D2B54", "MIDDLE", all)))
                .hasMessageContaining("where the logo goes");
        assertThatThrownBy(() -> policy.check(null, new Chosen("#0D2B54", "HEADER_RIGHT", List.of())))
                .hasMessageContaining("at least one detail");
        // Date of birth became a choice (owner, 2026-12-06); Aadhaar never is.
        assertThatThrownBy(() -> policy.check(null, new Chosen("#0D2B54", "HEADER_RIGHT", List.of("AADHAAR"))))
                .hasMessageContaining("cannot show that detail");
    }

    @Test
    @DisplayName("staff details: all five by default; refused with none, or with a student or private detail")
    void staffDetails() {
        assertThat(IdCardDesignPolicy.DEFAULT.staffFields())
                .containsExactly("EMPLOYEE_ID", "DEPARTMENT", "BLOOD_GROUP", "JOINING_DATE", "VALID_TILL");
        // Further staff details became choices (owner, 2026-12-06), each off by default.
        assertThat(policy.choices(null).staffFields()).containsAll(IdCardDesignPolicy.DEFAULT.staffFields());
        List<String> student = IdCardDesignPolicy.DEFAULT.fields();
        // A design chosen without staff details (as before staff cards) keeps all of them.
        assertThat(policy.check(null, new Chosen("#0D2B54", "HEADER_RIGHT", student)).staffFields())
                .isEqualTo(IdCardDesignPolicy.DEFAULT.staffFields());

        assertThatThrownBy(() -> policy.check(null, new Chosen("#0D2B54", "HEADER_RIGHT", student, List.of())))
                .hasMessage("Keep at least one detail on staff cards.");
        for (String notAllowed : List.of("ROLL_NUMBER", "CLASS_SECTION", "PHONE", "ADDRESS", "FATHER_NAME",
                "SALARY", "AADHAAR")) {
            assertThatThrownBy(() -> policy.check(null, new Chosen("#0D2B54", "HEADER_RIGHT", student, List.of(notAllowed))))
                    .as(notAllowed).hasMessage("A staff card cannot show that detail.");
        }
        // And the staff details are not a student's.
        assertThatThrownBy(() -> policy.check(null, new Chosen("#0D2B54", "HEADER_RIGHT", List.of("EMPLOYEE_ID"))))
                .hasMessage("A student card cannot show that detail.");

        var template = policy.template(policy.check(null, new Chosen("#0D2B54", "HEADER_RIGHT", student,
                List.of("VALID_TILL", "VALID_TILL", "EMPLOYEE_ID"))));
        assertThat(template.staffFields()).containsExactly(IdCardTemplate.Field.VALID_TILL, IdCardTemplate.Field.EMPLOYEE_ID);
    }

    @Test
    @DisplayName("a custom dark colour is fine, tidied to capitals; repeated details are kept once, in order")
    void tidied() {
        Chosen checked = policy.check(null, new Chosen(" #7a1f2b ", "HEADER_LEFT",
                List.of("ROLL_NUMBER", "CLASS_SECTION", "ROLL_NUMBER")));
        assertThat(checked).isEqualTo(new Chosen("#7A1F2B", "HEADER_LEFT", List.of("ROLL_NUMBER", "CLASS_SECTION")));
        IdCardTemplate template = policy.template(checked);
        assertThat(template.brand()).isEqualTo(new Color(0x7A, 0x1F, 0x2B));
        assertThat(template.logo()).isEqualTo(IdCardTemplate.LogoPosition.HEADER_LEFT);
        assertThat(template.fields()).containsExactly(IdCardTemplate.Field.ROLL_NUMBER, IdCardTemplate.Field.CLASS_SECTION);
    }

    @Test
    @DisplayName("the curves suit the colour: gold and white for maroon, purple, green and teal; green and yellow for the rest")
    void curvesForReadyColours() {
        var goldWhite = List.of("Maroon", "Purple", "Green", "Teal");
        for (var colour : IdCardDesignPolicy.COLOURS) {
            assertThat(colour.curves()).as(colour.name()).isEqualTo(goldWhite.contains(colour.name())
                    ? IdCardDesignPolicy.Curves.GOLD_WHITE : IdCardDesignPolicy.Curves.GREEN_YELLOW);
            // The rule used for a school's own colour gives each ready colour the same pair.
            assertThat(IdCardDesignPolicy.Curves.suiting(Color.decode(colour.hex()))).as(colour.name() + " by rule")
                    .isEqualTo(colour.curves());
        }
    }

    @Test
    @DisplayName("a school's own colour gets the pair that reads better: blues, greys and browns green and yellow; greens, reds and purples gold and white")
    void curvesForOwnColour() {
        assertThat(IdCardDesignPolicy.curvesFor("#003366")).as("dark blue").isEqualTo(IdCardDesignPolicy.Curves.GREEN_YELLOW);
        assertThat(IdCardDesignPolicy.curvesFor("#333333")).as("charcoal").isEqualTo(IdCardDesignPolicy.Curves.GREEN_YELLOW);
        assertThat(IdCardDesignPolicy.curvesFor("#5D4037")).as("dark brown").isEqualTo(IdCardDesignPolicy.Curves.GREEN_YELLOW);
        assertThat(IdCardDesignPolicy.curvesFor("#8B0000")).as("dark red").isEqualTo(IdCardDesignPolicy.Curves.GOLD_WHITE);
        assertThat(IdCardDesignPolicy.curvesFor("#2E7D32")).as("forest green").isEqualTo(IdCardDesignPolicy.Curves.GOLD_WHITE);
        assertThat(IdCardDesignPolicy.curvesFor("#4A148C")).as("deep purple").isEqualTo(IdCardDesignPolicy.Curves.GOLD_WHITE);
        assertThat(IdCardDesignPolicy.curvesFor("#880E4F")).as("deep pink").isEqualTo(IdCardDesignPolicy.Curves.GOLD_WHITE);
    }

    @Test
    @DisplayName("a card in each ready colour draws, its band in that colour")
    void eachColourDraws() throws IOException {
        var school = new IdCardPdf.School("Greenfield Public School", "12 MG Road, Mysuru", "0821 245 6789",
                IdCardPdfTest.solid(Color.WHITE), null, "2026-27", LocalDate.of(2027, 3, 31));
        String folder = System.getProperty("id-card.sample");
        for (var colour : IdCardDesignPolicy.COLOURS) {
            IdCardTemplate design = policy.template(new Chosen(colour.hex(), "HEADER_RIGHT", IdCardDesignPolicy.DEFAULT.fields()));
            byte[] pdf = IdCardPdf.write(design, school, List.of(
                    new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", IdCardPdfTest.solid(new Color(200, 170, 140)))));
            try (var document = Loader.loadPDF(pdf)) {
                BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 72);
                // The first card's corner, gaps between cards included (2026-12-06).
                int left = Math.round(IdCardPdf.sheetLeft(IdCardPdf.ACROSS, IdCardPdf.WIDTH));
                int top = Math.round(IdCardPdf.sheetTop(IdCardPdf.DOWN, IdCardPdf.HEIGHT));
                assertThat(new Color(page.getRGB(left + 6, top + 4))).as(colour.name()).isEqualTo(Color.decode(colour.hex()));
                // The curve beside the strip, halfway down the card, in the colour's own first curve.
                Color first = colour.curves().first;
                int closest = Integer.MAX_VALUE;
                for (int x = left + 8; x < left + 34; x++) {
                    Color c = new Color(page.getRGB(x, top + 130));
                    closest = Math.min(closest, Math.abs(c.getRed() - first.getRed())
                            + Math.abs(c.getGreen() - first.getGreen()) + Math.abs(c.getBlue() - first.getBlue()));
                }
                assertThat(closest).as(colour.name() + " curve").isLessThan(90);
                if (folder != null) {
                    BufferedImage big = new PDFRenderer(document).renderImageWithDPI(0, 150);
                    float s = 150 / 72f;
                    ImageIO.write(big.getSubimage(Math.round(left * s), Math.round(top * s),
                                    Math.round(IdCardPdf.WIDTH * s), Math.round(IdCardPdf.HEIGHT * s)),
                            "png", new File(folder, "colour-" + colour.name().replace(' ', '-').toLowerCase() + ".png"));
                }
            }
        }
    }
}

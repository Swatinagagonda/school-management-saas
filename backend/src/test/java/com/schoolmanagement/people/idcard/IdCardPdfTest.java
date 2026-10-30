package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.pdf.PdfFonts;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The ID card PDF on its own: pages, what each card says and does not say,
 * and Indian scripts. Set -Did-card.sample=<folder> to also save the pages
 * as pictures to look at.
 */
@DisplayName("ID card PDF")
class IdCardPdfTest {

    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School",
            "12 MG Road, Mysuru", "0821 245 6789", png(Color.GREEN), LocalDate.of(2027, 3, 31));

    @Test
    @DisplayName("ten cards to an A4 page: 1 card is one page, 10 is one, 11 is two")
    void pages() throws IOException {
        assertThat(pageCount(IdCardPdf.write(SCHOOL, cards(1)))).isEqualTo(1);
        assertThat(pageCount(IdCardPdf.write(SCHOOL, cards(10)))).isEqualTo(1);
        assertThat(pageCount(IdCardPdf.write(SCHOOL, cards(11)))).isEqualTo(2);
    }

    @Test
    @DisplayName("a card shows the school, the child's class, roll number, blood group and validity, and a line for the principal")
    void whatACardSays() throws IOException {
        String text = text(IdCardPdf.write(SCHOOL, List.of(
                new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", png(Color.ORANGE)))));
        assertThat(text).contains("Greenfield Public School", "12 MG Road, Mysuru", "Phone: 0821 245 6789",
                "Asha Rao", "Grade 5 – A", "Roll no.", "12", "Blood group", "B+", "Valid till 31-03-2027", "Principal");
    }

    @Test
    @DisplayName("what is not known is left off: no class, roll number, blood group, address, phone, logo or photo")
    void blanksLeftOff() throws IOException {
        var bare = new IdCardPdf.School("Greenfield Public School", null, null, null, null);
        String text = text(IdCardPdf.write(bare, List.of(new IdCardPdf.Card("Asha Rao", null, null, null, null))));
        assertThat(text).contains("Asha Rao", "Photo", "Principal")
                .doesNotContain("Class", "Roll no.", "Blood group", "Phone", "Valid till");
    }

    @Test
    @DisplayName("Kannada and Hindi names are in the PDF, searchable, beside English")
    void indianScripts() throws IOException {
        byte[] pdf = IdCardPdf.write(SCHOOL, List.of(
                new IdCardPdf.Card("ಅನನ್ಯಾ ರಾವ್", "Grade 5 – A", "3", null, null),
                new IdCardPdf.Card("आरव शर्मा", "Grade 5 – A", "4", "O+", null),
                new IdCardPdf.Card("Lakshmi ಲಕ್ಷ್ಮಿ", "Grade 5 – A", "5", null, null)));
        assertThat(text(pdf)).contains("ಅನನ್ಯಾ ರಾವ್", "आरव शर्मा", "ಲಕ್ಷ್ಮಿ");
        sample(pdf, "indian-scripts");
    }

    @Test
    @DisplayName("Kannada and Devanagari letters are joined by the text engine, not printed one by one")
    void shaping() {
        // ಕ್ಷ is ka, virama, ssa: three characters, one joined letter.
        assertThat(glyphs(PdfFonts.Script.KANNADA, "ಕ್ಷ")).isLessThan(3);
        // क्ष likewise in Devanagari.
        assertThat(glyphs(PdfFonts.Script.DEVANAGARI, "क्ष")).isLessThan(3);
    }

    @Test
    @DisplayName("a long name or school name goes onto two lines rather than being cut short")
    void longNames() throws IOException {
        var school = new IdCardPdf.School("Sri Venkateshwara Higher Primary and High School of the Greater Mysuru Educational Trust",
                "Plot 1234, 5th Cross, 6th Main, Vijayanagar 2nd Stage, Mysuru 570017, Karnataka", "0821 245 6789",
                null, LocalDate.of(2027, 3, 31));
        byte[] pdf = IdCardPdf.write(school, List.of(new IdCardPdf.Card(
                "Venkata Subrahmanya Lakshminarasimha Chakravarthy", "Grade 10 – Blue", "41", "AB+", null)));
        assertThat(text(pdf)).contains("Venkata Subrahmanya", "Chakravarthy", "Greater Mysuru Educational Trust")
                .doesNotContain("…");
        sample(pdf, "long-names");
    }

    @Test
    @DisplayName("a photo that is not a picture is shown as the empty frame, not an error")
    void brokenPhoto() throws IOException {
        byte[] pdf = IdCardPdf.write(SCHOOL, List.of(new IdCardPdf.Card("Asha Rao", null, null, null, new byte[] {1, 2, 3})));
        assertThat(text(pdf)).contains("Photo");
    }

    @Test
    @DisplayName("a full section prints")
    void fullSection() throws IOException {
        byte[] pdf = IdCardPdf.write(SCHOOL, cards(12));
        assertThat(text(pdf)).contains("Student 1 ", "Student 12");
        sample(pdf, "section");
    }

    // =====================================================================

    private static List<IdCardPdf.Card> cards(int n) {
        List<IdCardPdf.Card> cards = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            cards.add(new IdCardPdf.Card("Student " + i + " Rao", "Grade 5 – A", String.valueOf(i),
                    i % 3 == 0 ? null : "B+", i % 2 == 0 ? png(new Color(40 * (i % 6), 120, 200)) : null));
        }
        return cards;
    }

    private static int glyphs(PdfFonts.Script script, String text) {
        String family = script == PdfFonts.Script.KANNADA ? "NotoSansKannada" : "NotoSansDevanagari";
        try (var in = IdCardPdfTest.class.getResourceAsStream("/fonts/" + family + "-Regular.ttf")) {
            Font font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(12f);
            char[] chars = text.toCharArray();
            return font.layoutGlyphVector(new FontRenderContext(null, true, true), chars, 0, chars.length,
                    Font.LAYOUT_LEFT_TO_RIGHT).getNumGlyphs();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] png(Color color) {
        BufferedImage image = new BufferedImage(120, 160, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 120, 160);
        g.setColor(Color.WHITE);
        g.fillOval(30, 30, 60, 60);
        g.dispose();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static int pageCount(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return document.getNumberOfPages();
        }
    }

    static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static void sample(byte[] pdf, String name) throws IOException {
        String folder = System.getProperty("id-card.sample");
        if (folder == null) {
            return;
        }
        try (PDDocument document = Loader.loadPDF(pdf)) {
            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 200);
            ImageIO.write(page.getSubimage(0, 0, page.getWidth(), page.getHeight() / 3), "png",
                    new File(folder, "id-card-" + name + ".png"));
        }
    }
}

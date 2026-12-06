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
            "12 MG Road, Mysuru", "0821 245 6789", solid(Color.GREEN), null, "2026-2027", LocalDate.of(2027, 3, 31));

    @Test
    @DisplayName("nine standing cards to an A4 page: 1 card is one page, 9 is one, 10 is two")
    void pages() throws IOException {
        assertThat(pageCount(IdCardPdf.write(SCHOOL, cards(1)))).isEqualTo(1);
        assertThat(pageCount(IdCardPdf.write(SCHOOL, cards(9)))).isEqualTo(1);
        assertThat(pageCount(IdCardPdf.write(SCHOOL, cards(10)))).isEqualTo(2);
    }

    @Test
    @DisplayName("a card shows the school in capitals, the session, IDENTITY CARD, the child's class, roll number, blood group and validity, and Principal")
    void whatACardSays() throws IOException {
        String text = text(IdCardPdf.write(SCHOOL, List.of(
                new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", png(Color.ORANGE)))));
        // The session reads upwards: the PDF reader returns it in pieces, so it is looked for whole.
        assertThat(text.replace(System.lineSeparator(), "")).contains("2026-2027");
        // The name wraps beside the logo: read across its lines.
        assertThat(text.replace(System.lineSeparator(), " ")).contains("GREENFIELD PUBLIC SCHOOL");
        assertThat(text).contains("12 MG Road, Mysuru", "Ph: 0821 245 6789",
                "IDENTITY CARD", "Asha Rao", "CLASS & SEC", "Grade 5 – A", "ROLL NO", "12", "BLOOD GROUP", "B+",
                "VALID TILL", "31-03-2027", "Principal");
    }

    @Test
    @DisplayName("with the principal's signature: it prints above Principal, as a picture")
    void signature() throws IOException {
        var signed = new IdCardPdf.School("Greenfield Public School", null, null, null, png(Color.BLUE), "2026-2027", null);
        byte[] pdf = IdCardPdf.write(signed, List.of(new IdCardPdf.Card("Asha Rao", null, null, null, null)));
        assertThat(text(pdf)).contains("Principal");
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getPage(0).getResources().getXObjectNames()).hasSize(1);
        }
        sample(pdf, "signature");
    }

    @Test
    @DisplayName("what is not known is left off: no class, roll number, blood group, address, phone, logo or photo")
    void blanksLeftOff() throws IOException {
        var bare = new IdCardPdf.School("Greenfield Public School", null, null, null, null, null, null);
        String text = text(IdCardPdf.write(bare, List.of(new IdCardPdf.Card("Asha Rao", null, null, null, null))));
        assertThat(text).contains("Asha Rao", "Photo", "Principal")
                .doesNotContain("CLASS", "ROLL NO", "BLOOD GROUP", "Ph:", "VALID TILL", "2026");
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
                null, null, "2026-2027", LocalDate.of(2027, 3, 31));
        byte[] pdf = IdCardPdf.write(school, List.of(new IdCardPdf.Card(
                "Venkata Subrahmanya Lakshminarasimha Chakravarthy", "Grade 10 – Blue", "41", "AB+", null)));
        assertThat(text(pdf)).contains("Venkata Subrahmanya", "Chakravarthy", "SRI VENKATESHWARA", "MYSURU EDUCATIONAL TRUST",
                        "Mysuru 570017, Karnataka")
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
        assertThat(text(pdf)).contains("Student 1 Rao", "Student 12 Rao");
        sample(pdf, "section");
    }

    // ------------------------------------------------------- the template

    @Test
    @DisplayName("the template decides which details print, and in what order")
    void templateFields() throws IOException {
        var design = IdCardTemplate.CLASSIC.withFields(List.of(IdCardTemplate.Field.VALID_TILL, IdCardTemplate.Field.CLASS_SECTION));
        String text = text(IdCardPdf.write(design, SCHOOL, List.of(new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", null))));
        assertThat(text).contains("VALID TILL", "CLASS & SEC").doesNotContain("ROLL NO", "BLOOD GROUP");
        assertThat(text.indexOf("VALID TILL")).isLessThan(text.indexOf("CLASS & SEC"));
    }

    @Test
    @DisplayName("the template's brand colour fills the band; the logo sits in the corner it names")
    void templateColourAndLogo() throws IOException {
        var red = IdCardTemplate.CLASSIC.withBrand(Color.RED);
        BufferedImage right = firstCard(IdCardPdf.write(red, SCHOOL, List.of(new IdCardPdf.Card("Asha Rao", null, null, null, null))));
        // Band colour, at the band's left end.
        assertThat(new Color(right.getRGB(6, 4))).isEqualTo(Color.RED);
        // The logo (all green) in the top right corner; red at the top left.
        int bandMiddle = 24;
        assertThat(isGreen(right.getRGB(130, bandMiddle))).isTrue();
        assertThat(isGreen(right.getRGB(23, bandMiddle))).isFalse();

        BufferedImage left = firstCard(IdCardPdf.write(red.withLogo(IdCardTemplate.LogoPosition.HEADER_LEFT), SCHOOL,
                List.of(new IdCardPdf.Card("Asha Rao", null, null, null, null))));
        assertThat(isGreen(left.getRGB(23, bandMiddle))).isTrue();
        assertThat(isGreen(left.getRGB(130, bandMiddle))).isFalse();
    }

    @Test
    @DisplayName("the photo sits large in the middle of the card, the name under it")
    void photoInTheMiddle() throws IOException {
        BufferedImage card = firstCard(IdCardPdf.write(SCHOOL, List.of(
                new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", solid(Color.BLUE)))));
        // Across the middle of the space right of the strip, and tall: blue well above and below its centre.
        int middle = 22 + (153 - 6 - 22) / 2;
        assertThat(isBlue(card.getRGB(middle, 72))).isTrue();
        assertThat(isBlue(card.getRGB(middle, 138))).isTrue();
        assertThat(isBlue(card.getRGB(middle - 25, 105))).isTrue();
        assertThat(isBlue(card.getRGB(middle + 25, 105))).isTrue();
        assertThat(isBlue(card.getRGB(30, 200))).isFalse();
    }

    @Test
    @DisplayName("a signature photographed on grey paper prints as ink only, even one stored before cleaning")
    void signatureInkOnly() throws IOException {
        BufferedImage photographed = com.schoolmanagement.common.storage.TestImages.signature(
                new Color(170, 170, 168), new Color(25, 30, 60));
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(photographed, "png", png);
        var school = new IdCardPdf.School("Greenfield Public School", null, null, null, png.toByteArray(), null, null);
        BufferedImage card = firstCard(IdCardPdf.write(school, List.of(new IdCardPdf.Card("Asha Rao", null, null, null, null))));

        // The signature's box, above "Principal": the card's own background where the paper was.
        Color corner = new Color(card.getRGB(96, 214));
        assertThat(corner.getRed()).as("no grey paper").isGreaterThan(225);
        assertThat(corner.getBlue()).isGreaterThan(235);
        // And the pen stroke across its middle: the darkest point of a short strip down through it.
        int darkest = 765;
        for (int y = 212; y <= 228; y++) {
            Color c = new Color(card.getRGB(120, y));
            darkest = Math.min(darkest, c.getRed() + c.getGreen() + c.getBlue());
        }
        assertThat(darkest).isLessThan(450);
    }

    // ------------------------------------------------------- staff cards

    @Test
    @DisplayName("a staff card: the designation under the name, then the staff details, and STAFF on a solid strip along the bottom")
    void staffCard() throws IOException {
        var details = new java.util.EnumMap<IdCardTemplate.Field, java.util.Optional<String>>(IdCardTemplate.Field.class);
        details.put(IdCardTemplate.Field.EMPLOYEE_ID, java.util.Optional.of("EMP-0042"));
        details.put(IdCardTemplate.Field.DEPARTMENT, java.util.Optional.of("Mathematics"));
        details.put(IdCardTemplate.Field.BLOOD_GROUP, java.util.Optional.empty());
        details.put(IdCardTemplate.Field.JOINING_DATE, java.util.Optional.of("01-04-2020"));
        byte[] pdf = IdCardPdf.write(IdCardTemplate.CLASSIC, SCHOOL,
                List.of(IdCardPdf.Card.staff("Ravi Kumar", "Senior Teacher", details, png(Color.ORANGE))));

        String text = text(pdf);
        assertThat(text).contains("Ravi Kumar", "Senior Teacher", "EMP ID", "EMP-0042", "DEPT / SUBJECT",
                "Mathematics", "JOINED", "01-04-2020", "VALID TILL", "31-03-2027", "Principal", "STAFF");
        // No blood group given: the detail is left off, not printed empty. No student details either.
        assertThat(text).doesNotContain("BLOOD GROUP", "CLASS & SEC", "ROLL NO");
        assertThat(text.indexOf("Ravi Kumar")).isLessThan(text.indexOf("Senior Teacher"));
        assertThat(text.indexOf("Senior Teacher")).isLessThan(text.indexOf("EMP ID"));

        // The strip: the second curve colour right across the bottom, on both sides of STAFF.
        BufferedImage card = firstCard(pdf);
        Color strip = IdCardTemplate.CLASSIC.accent2();
        int bottom = Math.round(IdCardPdf.HEIGHT) - 6;
        assertThat(near(card.getRGB(12, bottom), strip)).isTrue();
        assertThat(near(card.getRGB(Math.round(IdCardPdf.WIDTH) - 12, bottom), strip)).isTrue();
        assertThat(near(card.getRGB(12, bottom - 30), strip)).as("only a strip, not the card").isFalse();
    }

    @Test
    @DisplayName("a staff card's QR code, bottom left on the strip, reads back as the link it was given")
    void staffQr() throws IOException {
        String link = "HTTPS://APP.SCHOOLSOFT.IN/V/3F9A1C7E5B2D4A6F8E0C1B3D5F7A9C2E";
        byte[] pdf = IdCardPdf.write(IdCardTemplate.CLASSIC, SCHOOL, List.of(IdCardPdf.Card.staff("Ravi Kumar", "Teacher",
                java.util.Map.of(IdCardTemplate.Field.EMPLOYEE_ID, java.util.Optional.of("EMP-0042")), null, link)));
        assertThat(qr(pdf)).contains(link);
        // In the bottom left corner: white with black squares, where the strip would be yellow.
        BufferedImage card = firstCard(pdf);
        assertThat(near(card.getRGB(Math.round(IdCardPdf.WIDTH) - 12, Math.round(IdCardPdf.HEIGHT) - 6),
                IdCardTemplate.CLASSIC.accent2())).as("the strip, right of the code").isTrue();
        // STAFF still reads, beside the code.
        assertThat(text(pdf)).contains("STAFF");
        // Without a link, no code.
        assertThat(qr(IdCardPdf.write(IdCardTemplate.CLASSIC, SCHOOL, List.of(IdCardPdf.Card.staff("Ravi Kumar",
                "Teacher", java.util.Map.of(), null))))).isEmpty();
    }

    @Test
    @DisplayName("a student's card never has a QR code")
    void studentNoQr() throws IOException {
        assertThat(qr(IdCardPdf.write(SCHOOL, List.of(new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+",
                png(Color.ORANGE)))))).isEmpty();
    }

    @Test
    @DisplayName("a student's card has no STAFF strip and no staff details")
    void studentCardIsNotStaff() throws IOException {
        String text = text(IdCardPdf.write(SCHOOL, List.of(new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "12", "B+", null))));
        assertThat(text).doesNotContain("STAFF", "EMP ID", "DEPT / SUBJECT", "JOINED");
    }

    @Test
    @DisplayName("the template decides which staff details print, and in what order")
    void staffTemplateFields() throws IOException {
        var design = IdCardTemplate.CLASSIC.withStaffFields(List.of(IdCardTemplate.Field.JOINING_DATE, IdCardTemplate.Field.EMPLOYEE_ID));
        var details = java.util.Map.of(
                IdCardTemplate.Field.EMPLOYEE_ID, java.util.Optional.of("EMP-0042"),
                IdCardTemplate.Field.DEPARTMENT, java.util.Optional.of("Mathematics"),
                IdCardTemplate.Field.JOINING_DATE, java.util.Optional.of("01-04-2020"));
        String text = text(IdCardPdf.write(design, SCHOOL, List.of(IdCardPdf.Card.staff("Ravi Kumar", "Teacher", details, null))));
        assertThat(text).contains("JOINED", "EMP ID").doesNotContain("DEPT / SUBJECT", "Mathematics", "VALID TILL");
        assertThat(text.indexOf("JOINED")).isLessThan(text.indexOf("EMP ID"));
    }

    /** The QR code on the first page, read as a phone would, at 200 dpi; empty when there is none. */
    static java.util.Optional<String> qr(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 200);
            int[] pixels = page.getRGB(0, 0, page.getWidth(), page.getHeight(), null, 0, page.getWidth());
            var bitmap = new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(
                    new com.google.zxing.RGBLuminanceSource(page.getWidth(), page.getHeight(), pixels)));
            return java.util.Optional.of(new com.google.zxing.qrcode.QRCodeReader().decode(bitmap,
                    java.util.Map.of(com.google.zxing.DecodeHintType.TRY_HARDER, true)).getText());
        } catch (com.google.zxing.NotFoundException | com.google.zxing.ChecksumException
                 | com.google.zxing.FormatException e) {
            return java.util.Optional.empty();
        }
    }

    private static boolean near(int rgb, Color expected) {
        Color c = new Color(rgb);
        return Math.abs(c.getRed() - expected.getRed()) < 12 && Math.abs(c.getGreen() - expected.getGreen()) < 12
                && Math.abs(c.getBlue() - expected.getBlue()) < 12;
    }

    /** The first card of the first page at one pixel a point, from its top left corner. */
    private static BufferedImage firstCard(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, 72);
            // The first card's corner, gaps between cards included (2026-12-06).
            int left = Math.round(IdCardPdf.sheetLeft(IdCardPdf.ACROSS, IdCardPdf.WIDTH));
            int top = Math.round(IdCardPdf.sheetTop(IdCardPdf.DOWN, IdCardPdf.HEIGHT));
            return page.getSubimage(left, top, Math.round(IdCardPdf.WIDTH), Math.round(IdCardPdf.HEIGHT));
        }
    }

    private static boolean isGreen(int rgb) {
        Color c = new Color(rgb);
        return c.getGreen() > 200 && c.getRed() < 80 && c.getBlue() < 80;
    }

    private static boolean isBlue(int rgb) {
        Color c = new Color(rgb);
        return c.getBlue() > 180 && c.getRed() < 90 && c.getGreen() < 90;
    }

    static byte[] solid(Color color) {
        BufferedImage image = new BufferedImage(120, 150, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 120, 150);
        g.dispose();
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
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
            ImageIO.write(page.getSubimage(0, 0, page.getWidth(), page.getHeight() * 37 / 100), "png",
                    new File(folder, "id-card-" + name + ".png"));
        }
    }
}

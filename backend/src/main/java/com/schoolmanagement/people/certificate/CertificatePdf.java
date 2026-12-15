package com.schoolmanagement.people.certificate;

import com.schoolmanagement.common.pdf.PdfFonts;
import com.schoolmanagement.common.pdf.PdfLetterhead;
import com.schoolmanagement.common.pdf.PdfText;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * A student's certificate (owner, 2026-12-13, step C2; design 2026-12-14; wording 2026-12-15): A4 landscape in deep blue
 * and gold, our own drawing. One layout for every award: the school's name and logo (filled in by itself), the title
 * "Certificate of …", "This is to certify that", the student, their class and school year, one short line saying what it
 * is for and the school's words of congratulation, then the class teacher's and the principal's signature lines, the
 * date of issue and the serial; the same gold "AWARD" badge on every award (owner, 2026-12-16). One page each.
 * Kannada and Devanagari names are shaped by {@link PdfText}. Never a QR code or a barcode.
 */
final class CertificatePdf {

    /** One certificate as printed. */
    record Printed(String serial, LocalDate issuedOn, String issuedBy, String studentName, String className,
                   CertificateKind kind, String title, String reason, LocalDate periodFrom, LocalDate periodTo,
                   String yearName, String academicYear) {

        /** "Certificate of …": the same for every award, and the same on a reprint. */
        String heading() {
            return kind.heading(title);
        }
    }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final PDRectangle PAGE = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final float WIDTH = PAGE.getWidth();
    private static final float HEIGHT = PAGE.getHeight();
    /** The middle of the space the words use: a little right of the page's middle, clear of the curve at the left. */
    private static final float CX = 470;
    private static final Color PAPER = new Color(248, 247, 243);
    private static final Color NAVY = new Color(16, 37, 66);
    private static final Color GOLD = new Color(193, 148, 60);
    private static final Color GOLD_LIGHT = new Color(231, 199, 125);
    private static final Color GOLD_DARK = new Color(146, 104, 36);
    private static final Color MUTED = new Color(88, 96, 110);

    private CertificatePdf() {
    }

    static byte[] write(PdfLetterhead.Head school, byte[] signature, List<Printed> certificates) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle(certificates.size() == 1
                    ? certificates.get(0).heading() : "Certificates");
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText sans = new PdfText(document);
            PdfText serif = new PdfText(document, PdfFonts.Family.NOTO_SERIF);
            PdfLetterhead.Images images = PdfLetterhead.images(document, school);
            PDImageXObject sign = signature(document, signature);
            for (Printed c : certificates) {
                PDPage page = new PDPage(PAGE);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.setNonStrokingColor(PAPER);
                    content.addRect(0, 0, WIDTH, HEIGHT);
                    content.fill();
                    shapes(content);
                    badge(sans, content, c.issuedOn().getYear());
                    one(sans, serif, content, school, images, c, sign);
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void one(PdfText sans, PdfText serif, PDPageContentStream content, PdfLetterhead.Head school,
                            PdfLetterhead.Images images, Printed c, PDImageXObject sign) throws IOException {
        // The school, filled in by itself.
        float y = HEIGHT - 52;
        PdfText.Lines name = serif.layout(school.name(), 400, 17, 11, true, 2);
        float logoW = 0;
        float logoH = 34;
        PDImageXObject logo = images.logo();
        if (logo != null) {
            logoW = Math.min(PdfLetterhead.wideLogoWidth(logoH, logo.getWidth(), logo.getHeight()),
                    logoH * logo.getWidth() / (float) logo.getHeight());
        }
        float nameW = 0;
        for (String line : name.lines()) {
            nameW = Math.max(nameW, serif.width(line, name.size(), true));
        }
        float startX = CX - (nameW + (logo == null ? 0 : logoW + 10)) / 2;
        if (logo != null) {
            content.drawImage(logo, startX, y - logoH / 2 - 2, logoW, logoH);
            startX += logoW + 10;
        }
        float ly = y;
        for (String line : name.lines()) {
            serif.draw(content, line, startX + (nameW - serif.width(line, name.size(), true)) / 2, ly, name.size(), true, NAVY);
            ly -= name.size() + 3;
        }
        if (school.address() != null && !school.address().isBlank()) {
            PdfText.Lines address = sans.layout(school.address(), 420, 8.5f, 7, false, 1);
            String line = address.lines().get(0);
            float middle = startX + nameW / 2;
            sans.draw(content, line, middle - sans.width(line, address.size(), false) / 2, ly - 2, address.size(), false, MUTED);
        }

        // The title: "CERTIFICATE", then "of …" on one line that never breaks, and a gold ornament.
        y = HEIGHT - 145;
        spaced(serif, content, "CERTIFICATE", y, 46, GOLD, 0.05f);
        y -= 32;
        String of = c.heading().substring("Certificate ".length());
        centred(serif, content, of, y, fit(serif, of, 450, 22, 14, false), false, GOLD_DARK);
        ornament(content, y - 16);
        y -= 46;
        centred(sans, content, "This is to certify that", y, 11, false, NAVY);

        // The student, their class and the school year.
        y -= 42;
        PdfText.Lines student = serif.layout(c.studentName(), 460, 32, 18, true, 2);
        for (String line : student.lines()) {
            centred(serif, content, line, y, student.size(), true, NAVY);
            y -= student.size() + 4;
        }
        rule(content, CX - 170, CX + 170, y + student.size() - 10, GOLD, 1.1f);
        List<String> about = new ArrayList<>();
        if (c.className() != null) {
            about.add("of " + c.className());
        }
        if (c.academicYear() != null) {
            about.add("Academic year " + c.academicYear());
        }
        if (!about.isEmpty()) {
            y -= 16;
            String cls = String.join("   ·   ", about);
            centred(sans, content, cls, y, fit(sans, cls, 460, 12, 9, false), false, NAVY);
        }

        // What it is for, then the school's words, the same for every award.
        y -= 28;
        String why = c.reason() != null ? c.reason() : forWhat(c);
        centred(serif, content, why, y, fit(serif, why, 480, 13, 8.5f, false), false, NAVY);
        y -= 24;
        for (String line : CLOSING) {
            centred(sans, content, line, y, 10, false, MUTED);
            y -= 14;
        }

        // The class teacher, the date and the principal.
        float base = 118;
        float column = 130;
        float teacherX = CX - 190 - column / 2;
        float dateX = CX - column / 2;
        float signX = CX + 190 - column / 2;
        rule(content, teacherX, teacherX + column, base, NAVY, 0.7f);
        label(sans, content, "Class Teacher", teacherX, column, base - 14);
        String day = DAY.format(c.issuedOn());
        serif.draw(content, day, dateX + (column - serif.width(day, 14, false)) / 2, base + 7, 14, false, NAVY);
        rule(content, dateX, dateX + column, base, NAVY, 0.7f);
        label(sans, content, "Date of issue", dateX, column, base - 14);
        if (sign != null) {
            float h = 38;
            float w = Math.min(column, h * sign.getWidth() / (float) sign.getHeight());
            content.drawImage(sign, signX + (column - w) / 2, base + 3, w, h);
        }
        rule(content, signX, signX + column, base, NAVY, 0.7f);
        label(sans, content, "Principal", signX, column, base - 14);
        centred(sans, content, "Ref. No.: " + c.serial(), 72, 8.5f, false, MUTED);
    }

    /** The school's words under the reason, the same on every certificate. */
    private static final String[] CLOSING = {
            "In recognition of the dedication, discipline and good conduct shown, this certificate is presented",
            "with our warm congratulations and best wishes for continued success.",
    };

    /** Two short gold lines with a small diamond between them, under the title. */
    private static void ornament(PDPageContentStream content, float y) throws IOException {
        rule(content, CX - 80, CX - 10, y, GOLD, 0.9f);
        rule(content, CX + 10, CX + 80, y, GOLD, 0.9f);
        content.setNonStrokingColor(GOLD);
        content.moveTo(CX, y + 4);
        content.lineTo(CX + 4, y);
        content.lineTo(CX, y - 4);
        content.lineTo(CX - 4, y);
        content.closePath();
        content.fill();
    }

    /**
     * A gold rosette at the top right with stars, "AWARD" and the year of issue in a deep blue middle (owner,
     * 2026-12-16: keep the badge). The same badge on every award; drawn, never a picture, a QR code or a barcode.
     */
    private static void badge(PdfText text, PDPageContentStream content, int year) throws IOException {
        float cx = WIDTH - 100;
        float cy = HEIGHT - 100;
        float r = 46;
        content.setNonStrokingColor(GOLD);
        int steps = 180;
        for (int i = 0; i <= steps; i++) {
            double a = 2 * Math.PI * i / steps;
            float rr = (float) (r + 3.2 * Math.cos(18 * a));
            float x = cx + rr * (float) Math.cos(a);
            float y = cy + rr * (float) Math.sin(a);
            if (i == 0) {
                content.moveTo(x, y);
            } else {
                content.lineTo(x, y);
            }
        }
        content.closePath();
        content.fill();
        content.setNonStrokingColor(GOLD_LIGHT);
        disc(content, cx, cy, r - 7);
        content.setNonStrokingColor(NAVY);
        disc(content, cx, cy, r - 10);
        content.setStrokingColor(GOLD);
        content.setLineWidth(0.8f);
        circle(content, cx, cy, r - 14);
        for (int i = -1; i <= 1; i++) {
            star(content, cx + i * 9, cy + 18 - Math.abs(i) * 1.5f, 3.4f);
        }
        float w = text.width("AWARD", 12, true);
        text.draw(content, "AWARD", cx - w / 2, cy - 3, 12, true, Color.WHITE);
        rule(content, cx - 18, cx + 18, cy - 8, GOLD, 0.6f);
        String y = String.valueOf(year);
        text.draw(content, y, cx - text.width(y, 9, false) / 2, cy - 20, 9, false, GOLD_LIGHT);
    }

    private static void star(PDPageContentStream content, float cx, float cy, float r) throws IOException {
        content.setNonStrokingColor(GOLD_LIGHT);
        for (int i = 0; i < 10; i++) {
            double a = Math.PI / 2 + i * Math.PI / 5;
            float rr = i % 2 == 0 ? r : r * 0.45f;
            float x = cx + rr * (float) Math.cos(a);
            float y = cy + rr * (float) Math.sin(a);
            if (i == 0) {
                content.moveTo(x, y);
            } else {
                content.lineTo(x, y);
            }
        }
        content.closePath();
        content.fill();
    }

    private static void disc(PDPageContentStream content, float cx, float cy, float r) throws IOException {
        path(content, cx, cy, r);
        content.fill();
    }

    private static void circle(PDPageContentStream content, float cx, float cy, float r) throws IOException {
        path(content, cx, cy, r);
        content.stroke();
    }

    private static void path(PDPageContentStream content, float cx, float cy, float r) throws IOException {
        float k = 0.5523f * r;
        content.moveTo(cx + r, cy);
        content.curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r);
        content.curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy);
        content.curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r);
        content.curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy);
        content.closePath();
    }

    /** The size at which the words fit on one line: the size asked for, or smaller down to the least. */
    private static float fit(PdfText text, String words, float max, float size, float least, boolean bold) {
        float w = text.width(words, size, bold);
        return w <= max ? size : Math.max(least, size * max / w);
    }

    /** The deep blue curve at the left and the wave at the bottom right, each edged in two golds. */
    private static void shapes(PDPageContentStream content) throws IOException {
        // Left: light gold, gold, then deep blue, each a little inside the last.
        sweep(content, GOLD_LIGHT, 345, 300);
        sweep(content, GOLD, 322, 270);
        sweep(content, NAVY, 300, 238);
        // A thin gold line along the top-left corner.
        content.setNonStrokingColor(GOLD);
        content.moveTo(0, HEIGHT);
        content.lineTo(120, HEIGHT);
        content.curveTo(60, HEIGHT - 30, 20, HEIGHT - 80, 0, HEIGHT - 140);
        content.closePath();
        content.fill();
        content.setNonStrokingColor(GOLD_LIGHT);
        content.moveTo(0, HEIGHT);
        content.lineTo(70, HEIGHT);
        content.curveTo(35, HEIGHT - 20, 10, HEIGHT - 50, 0, HEIGHT - 85);
        content.closePath();
        content.fill();

        // Bottom right: gold, then deep blue, then a gold edge at the very bottom.
        wave(content, GOLD_LIGHT, 118, 500);
        wave(content, GOLD, 103, 480);
        wave(content, NAVY, 86, 455);
        wave(content, GOLD, 24, 290);
    }

    private static void sweep(PDPageContentStream content, Color color, float bottom, float top) throws IOException {
        content.setNonStrokingColor(color);
        content.moveTo(0, 0);
        content.lineTo(bottom, 0);
        content.curveTo(bottom * 0.22f, HEIGHT * 0.16f, bottom * 0.12f, HEIGHT * 0.58f, top, HEIGHT);
        content.lineTo(0, HEIGHT);
        content.closePath();
        content.fill();
    }

    private static void wave(PDPageContentStream content, Color color, float rise, float reach) throws IOException {
        content.setNonStrokingColor(color);
        content.moveTo(WIDTH, 0);
        content.lineTo(WIDTH, rise);
        content.curveTo(WIDTH - reach * 0.3f, rise * 0.45f, WIDTH - reach * 0.7f, rise * 0.1f, WIDTH - reach, 0);
        content.closePath();
        content.fill();
    }

    private static void label(PdfText text, PDPageContentStream content, String word, float left, float width, float y)
            throws IOException {
        float w = text.width(word, 9, true);
        text.draw(content, word, left + (width - w) / 2, y, 9, true, NAVY);
    }

    /** The one short line saying what it is for, in our own words, when the office gave no line of its own. */
    static String forWhat(Printed c) {
        String when = c.yearName() != null ? " during the academic year " + c.yearName()
                : c.periodFrom() != null ? " from " + DAY.format(c.periodFrom()) + " to " + DAY.format(c.periodTo()) : "";
        String line = switch (c.kind()) {
            case ATTENDANCE_100 -> "for achieving 100% attendance" + when;
            case STUDENT_OF_CLASS -> "for being chosen Student of the Class" + when;
            case ACADEMIC_EXCELLENCE -> "for excellence in studies" + when;
            case MOST_IMPROVED -> "for the most improvement in studies and conduct" + when;
            case GOOD_CITIZENSHIP -> "for kindness, responsibility and respect for others" + when;
            case CUSTOM -> "in recognition of " + c.title() + when;
        };
        return line + ".";
    }

    private static PDImageXObject signature(PDDocument document, byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            return image == null ? null : LosslessFactory.createFromImage(document, image);
        } catch (IOException | RuntimeException e) {
            // A signature that cannot be read leaves the line to sign on, never a broken certificate.
            return null;
        }
    }

    private static void rule(PDPageContentStream content, float left, float right, float y, Color color, float width)
            throws IOException {
        content.setStrokingColor(color);
        content.setLineWidth(width);
        content.moveTo(left, y);
        content.lineTo(right, y);
        content.stroke();
    }

    /** Capital letters spread a little apart, centred on the words' middle. */
    private static void spaced(PdfText text, PDPageContentStream content, String word, float y, float size,
                               Color color, float spread) throws IOException {
        float gap = size * spread;
        float total = -gap;
        for (int i = 0; i < word.length(); i++) {
            total += text.width(String.valueOf(word.charAt(i)), size, true) + gap;
        }
        float x = CX - total / 2;
        for (int i = 0; i < word.length(); i++) {
            String ch = String.valueOf(word.charAt(i));
            if (!ch.isBlank()) {
                text.draw(content, ch, x, y, size, true, color);
            }
            x += text.width(ch, size, true) + gap;
        }
    }

    private static void centred(PdfText text, PDPageContentStream content, String line, float y, float size,
                                boolean bold, Color color) throws IOException {
        float w = text.width(line, size, bold);
        text.draw(content, line, CX - w / 2, y, size, bold, color);
    }
}

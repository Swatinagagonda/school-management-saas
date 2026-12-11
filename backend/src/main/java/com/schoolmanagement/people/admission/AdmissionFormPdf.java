package com.schoolmanagement.people.admission;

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
import java.util.List;

/**
 * The admission form as a PDF file (owner, 2026-11-06), the same sections as the printed form: the student
 * with their photo, this session's class, address and contact, parents and guardians, and the declaration
 * with signature lines. On the shared letterhead, watermark and "Printed on … by …".
 */
public final class AdmissionFormPdf {

    public record Field(String label, String value) {
    }

    record Parent(String relationship, String name, String phone, String occupation, String notes) {
    }

    private static final float MARGIN = 46;
    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final Color INK = PdfLetterhead.INK;
    private static final Color MUTED = PdfLetterhead.MUTED;
    private static final Color RULE = PdfLetterhead.RULE;
    private static final String DECLARATION = "I declare that the information given above is correct to the best of my "
            + "knowledge, and I agree to follow the rules of the school. I will tell the school office if any of it changes.";

    private AdmissionFormPdf() {
    }

    /** A block of label-above-value fields, {@code columns} to a row. */
    public record Section(String title, List<Field> fields, int columns) {
    }

    static byte[] write(PdfLetterhead.Head school, String admissionNumber, byte[] photo, List<Field> student,
                        List<Field> placement, List<Field> contact, List<Parent> parents) {
        return form(school, "Admission form", "Admission no. " + admissionNumber, photo,
                new Section("The student", student, 3),
                List.of(new Section("Class this session", placement, 3), new Section("Address and contact", contact, 2)),
                parents, DECLARATION, "Signature of parent or guardian", "Signature of the principal",
                // A parent copy and a school copy (owner, 2026-12-11), one page each.
                List.of("Parent copy", "School copy"));
    }

    /**
     * A one-page form on the letterhead (owner, 2026-11-07): the admission form, and the staff joining form.
     * The first section sits beside the photo; {@code parents} may be null for a form without them.
     */
    public static byte[] form(PdfLetterhead.Head school, String title, String numberLine, byte[] photo, Section first,
                              List<Section> sections, List<Parent> parents, String declaration, String leftSign,
                              String rightSign) {
        return form(school, title, numberLine, photo, first, sections, parents, declaration, leftSign, rightSign,
                java.util.Collections.singletonList(null));
    }

    /** The same form, one page per copy, each marked with its copy ("Parent copy"); a null copy is unmarked. */
    public static byte[] form(PdfLetterhead.Head school, String title, String numberLine, byte[] photo, Section first,
                              List<Section> sections, List<Parent> parents, String declaration, String leftSign,
                              String rightSign, List<String> copies) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle(title + " - " + numberLine);
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            PdfLetterhead.Images images = PdfLetterhead.images(document, school);
            float right = WIDTH - MARGIN;
            for (int copyIndex = 0; copyIndex < copies.size(); copyIndex++) {
            String copy = copies.get(copyIndex);
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);

            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                PdfLetterhead.watermark(text, content, school, images, PDRectangle.A4);
                if (copy != null) {
                    String mark = copy.toUpperCase(java.util.Locale.ROOT);
                    text.draw(content, mark, right - text.width(mark, 8.5f, true), HEIGHT - MARGIN - 2, 8.5f, true, MUTED);
                }
                float y = PdfLetterhead.draw(text, content, school, images, MARGIN, right - 150, HEIGHT - MARGIN);
                text.draw(content, title, right - text.width(title, 16, true), HEIGHT - MARGIN - 18, 16, true, INK);
                String number = numberLine;
                text.draw(content, number, right - text.width(number, 9.5f, true), HEIGHT - MARGIN - 34, 9.5f, true, INK);

                // The student, with the photo at the right.
                y -= 26;
                float photoTop = y + 10;
                PDImageXObject picture = image(document, photo);
                float boxW = 92;
                float boxH = 112;
                content.setStrokingColor(RULE);
                content.setLineWidth(0.6f);
                content.addRect(right - boxW, photoTop - boxH, boxW, boxH);
                content.stroke();
                if (picture != null) {
                    float scale = Math.min(boxW / picture.getWidth(), boxH / picture.getHeight());
                    float w = picture.getWidth() * scale;
                    float h = picture.getHeight() * scale;
                    content.drawImage(picture, right - boxW + (boxW - w) / 2, photoTop - boxH + (boxH - h) / 2, w, h);
                } else {
                    text.draw(content, "Photo", right - boxW / 2 - text.width("Photo", 9, false) / 2, photoTop - boxH / 2, 9, false, MUTED);
                }
                y = section(text, content, first.title(), y);
                y = grid(text, content, first.fields(), y, right - boxW - 14 - MARGIN, first.columns());
                y = Math.min(y, photoTop - boxH - 6);

                for (Section more : sections) {
                    y = section(text, content, more.title(), y - 10);
                    y = grid(text, content, more.fields(), y, right - MARGIN, more.columns());
                }

                if (parents != null) {
                y = section(text, content, "Parents and guardians", y - 10);
                float[] x = {MARGIN, MARGIN + 80, MARGIN + 210, MARGIN + 300, MARGIN + 395};
                float[] w = {76, 126, 86, 91, right - MARGIN - 395};
                String[] heads = {"Relationship", "Name", "Phone", "Occupation", "Notes"};
                for (int c = 0; c < heads.length; c++) {
                    text.drawFitted(content, heads[c], x[c], y, w[c], 9, 7, true, INK);
                }
                y -= 6;
                rule(content, y, right, PdfLetterhead.ACCENT, 0.8f);
                for (Parent p : parents) {
                    y -= 15;
                    String[] cells = {p.relationship(), p.name(), p.phone(), p.occupation(), p.notes()};
                    for (int c = 0; c < cells.length; c++) {
                        if (cells[c] != null) {
                            text.drawFitted(content, cells[c], x[c], y, w[c], 9.5f, 6.5f, c == 1, INK);
                        }
                    }
                    y -= 6;
                    rule(content, y, right, RULE, 0.5f);
                }
                if (parents.isEmpty()) {
                    y -= 15;
                    text.draw(content, "None recorded", MARGIN, y, 9.5f, false, MUTED);
                }
                }

                y = section(text, content, "Declaration", y - 18);
                PdfText.Lines words = text.layout(declaration, right - MARGIN, 10, 8, false);
                y = text.draw(content, words, MARGIN, y, right - MARGIN, words.size() + 4, false, INK);

                // Signature lines.
                float signY = Math.max(MARGIN + 34, y - 54);
                float half = (right - MARGIN - 40) / 2;
                for (int i = 0; i < 2; i++) {
                    float left = MARGIN + i * (half + 40);
                    content.setStrokingColor(INK);
                    content.setLineWidth(0.6f);
                    content.moveTo(left, signY);
                    content.lineTo(left + half, signY);
                    content.stroke();
                    String label = i == 0 ? leftSign : rightSign;
                    text.draw(content, label, left, signY - 12, 9, false, MUTED);
                }
                PdfLetterhead.footer(text, content, school, MARGIN, right, MARGIN - 18, copyIndex + 1, copies.size());
            }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A small uppercase heading; returns where the content under it starts. */
    private static float section(PdfText text, PDPageContentStream content, String title, float y) throws IOException {
        text.draw(content, title.toUpperCase(java.util.Locale.ROOT), MARGIN, y, 9.5f, true, INK);
        return y - 17;
    }

    /** Label above value, {@code columns} to a row; returns the y below the last row. */
    private static float grid(PdfText text, PDPageContentStream content, List<Field> fields, float y, float width, int columns)
            throws IOException {
        float colW = width / columns;
        for (int i = 0; i < fields.size(); i++) {
            int col = i % columns;
            if (col == 0 && i > 0) {
                y -= 30;
            }
            Field f = fields.get(i);
            float x = MARGIN + col * colW;
            text.drawFitted(content, f.label().toUpperCase(java.util.Locale.ROOT), x, y, colW - 8, 7.5f, 6, false, MUTED);
            text.drawFitted(content, f.value() == null || f.value().isBlank() ? "—" : f.value(), x, y - 12, colW - 8, 10, 7, false, INK);
        }
        return y - 30;
    }

    private static void rule(PDPageContentStream content, float y, float right, Color color, float width) throws IOException {
        content.setStrokingColor(color);
        content.setLineWidth(width);
        content.moveTo(MARGIN, y);
        content.lineTo(right, y);
        content.stroke();
    }

    private static PDImageXObject image(PDDocument document, byte[] bytes) throws IOException {
        if (bytes == null) {
            return null;
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            return null;
        }
        return image == null ? null : LosslessFactory.createFromImage(document, image);
    }
}

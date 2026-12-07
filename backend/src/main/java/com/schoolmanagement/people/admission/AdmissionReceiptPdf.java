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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * The admission receipt: one A4 page for the family, confirming the child
 * was admitted -- the school's header, the child and where they sit, their
 * parents, and a line for the office to sign. When a fee bill was made at admission, a second page shows
 * it with what was paid and the fee receipt numbers (owner, 2026-12-07); the fee receipts themselves are made
 * when fees are paid.
 */
final class AdmissionReceiptPdf {

    /** One line of label and value. */
    record Row(String label, String value) {
    }

    /** One parent or guardian. */
    record Parent(String name, String relationship, String phone) {
    }

    private static final float MARGIN = 56;
    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final float LABEL_WIDTH = 150;

    private static final Color INK = PdfLetterhead.INK;
    private static final Color MUTED = PdfLetterhead.MUTED;
    private static final Color RULE = PdfLetterhead.RULE;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private AdmissionReceiptPdf() {
    }

    static String day(LocalDate date) {
        return date == null ? null : DAY.format(date);
    }

    /** The school's letterhead, watermark and "Printed on … by …" are the shared ones (owner, 2026-11-06). */
    static byte[] write(PdfLetterhead.Head school, String studentName, List<Row> admission, List<Parent> parents) {
        return write(school, studentName, admission, parents, List.of());
    }

    /** With the fees paid at admission (owner, 2026-12-07); none, and the page is exactly as before. */
    static byte[] write(PdfLetterhead.Head school, String studentName, List<Row> admission, List<Parent> parents,
                        List<Row> fees) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Admission receipt - " + studentName);
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PdfText text = new PdfText(document);
            float right = WIDTH - MARGIN;
            float textWidth = right - MARGIN;

            PdfLetterhead.Images images = PdfLetterhead.images(document, school);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                PdfLetterhead.watermark(text, content, school, images, PDRectangle.A4);
                float y = PdfLetterhead.draw(text, content, school, images, MARGIN, right, HEIGHT - MARGIN);

                // The title.
                y -= 36;
                centred(text, content, "Admission receipt", y, 18, true, INK);
                y -= 22;
                centred(text, content, "This is to confirm that the student named below has been admitted to the school.",
                        y, 10, false, MUTED);

                // The admission.
                y -= 34;
                y = rows(text, content, admission, y, textWidth);

                // The parents.
                y -= 22;
                text.draw(content, "Parent or guardian", MARGIN, y, 12, true, INK);
                y -= 8;
                rule(content, y, right);
                for (Parent parent : parents) {
                    y -= 20;
                    text.drawFitted(content, parent.name(), MARGIN, y, 230, 11, 8, true, INK);
                    text.drawFitted(content, parent.relationship(), MARGIN + 240, y, 100, 11, 8, false, MUTED);
                    if (parent.phone() != null) {
                        text.drawFitted(content, parent.phone(), MARGIN + 350, y, right - MARGIN - 350, 11, 8, false, INK);
                    }
                }
                if (parents.isEmpty()) {
                    y -= 20;
                    text.draw(content, "None recorded", MARGIN, y, 11, false, MUTED);
                }

                // The office's signature and the seal.
                float bottom = MARGIN + 40;
                content.setStrokingColor(RULE);
                content.setLineWidth(0.8f);
                content.addRect(MARGIN, bottom - 10, 110, 70);
                content.stroke();
                float sealWidth = text.width("School seal", 9, false);
                text.draw(content, "School seal", MARGIN + (110 - sealWidth) / 2, bottom + 22, 9, false, MUTED);

                float signLeft = right - 190;
                content.setStrokingColor(MUTED);
                content.moveTo(signLeft, bottom + 20);
                content.lineTo(right, bottom + 20);
                content.stroke();
                float w = text.width("Received by (school office)", 10, false);
                text.draw(content, "Received by (school office)", signLeft + (190 - w) / 2, bottom + 6, 10, false, MUTED);

                PdfLetterhead.footer(text, content, school, MARGIN, right, MARGIN - 18, 1, fees.isEmpty() ? 1 : 2);
            }
            if (!fees.isEmpty()) {
                feesPage(document, text, images, school, studentName, fees);
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Page 2, the fees paid at admission (owner, 2026-12-07): the same letterhead, the student, the first fee bill
     * line by line, what was paid with the receipt numbers, and the balance.
     */
    private static void feesPage(PDDocument document, PdfText text, PdfLetterhead.Images images, PdfLetterhead.Head school,
                                 String studentName, List<Row> fees) throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        float right = WIDTH - MARGIN;
        try (PDPageContentStream content = new PDPageContentStream(document, page)) {
            PdfLetterhead.watermark(text, content, school, images, PDRectangle.A4);
            float y = PdfLetterhead.draw(text, content, school, images, MARGIN, right, HEIGHT - MARGIN);
            y -= 36;
            centred(text, content, "Fees at admission", y, 18, true, INK);
            y -= 22;
            centred(text, content, studentName, y, 11, false, MUTED);
            y -= 34;
            rows(text, content, fees, y, right - MARGIN);

            float bottom = MARGIN + 40;
            float signLeft = right - 190;
            content.setStrokingColor(MUTED);
            content.setLineWidth(0.8f);
            content.moveTo(signLeft, bottom + 20);
            content.lineTo(right, bottom + 20);
            content.stroke();
            float w = text.width("Received by (school office)", 10, false);
            text.draw(content, "Received by (school office)", signLeft + (190 - w) / 2, bottom + 6, 10, false, MUTED);
            PdfLetterhead.footer(text, content, school, MARGIN, right, MARGIN - 18, 2, 2);
        }
    }

    private static float rows(PdfText text, PDPageContentStream content, List<Row> rows, float y, float width)
            throws IOException {
        float right = MARGIN + width;
        rule(content, y + 14, right);
        for (Row row : rows) {
            text.draw(content, row.label(), MARGIN, y, 10.5f, false, MUTED);
            PdfText.Lines value = text.layout(row.value(), width - LABEL_WIDTH, 11.5f, 8, true);
            y = text.draw(content, value, MARGIN + LABEL_WIDTH, y, width - LABEL_WIDTH, value.size() + 3, true, INK);
            y -= 9;
            rule(content, y, right);
            y -= 15;
        }
        return y + 15;
    }

    private static void rule(PDPageContentStream content, float y, float right) throws IOException {
        content.setStrokingColor(RULE);
        content.setLineWidth(0.6f);
        content.moveTo(MARGIN, y);
        content.lineTo(right, y);
        content.stroke();
    }

    private static void centred(PdfText text, PDPageContentStream content, String line, float y, float size,
                                boolean bold, Color color) throws IOException {
        float w = text.width(line, size, bold);
        text.draw(content, line, (WIDTH - w) / 2, y, size, bold, color);
    }

}

package com.schoolmanagement.people.admission;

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
 * parents, and a line for the office to sign. Not a fee receipt; those are
 * made when fees are paid.
 */
final class AdmissionReceiptPdf {

    /** The school, as its header prints. */
    record School(String name, String address, String contact, byte[] logo) {
    }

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

    private static final Color BRAND = new Color(30, 64, 175);
    private static final Color INK = new Color(17, 24, 39);
    private static final Color MUTED = new Color(75, 85, 99);
    private static final Color RULE = new Color(209, 213, 219);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private AdmissionReceiptPdf() {
    }

    static String day(LocalDate date) {
        return date == null ? null : DAY.format(date);
    }

    static byte[] write(School school, String studentName, List<Row> admission, List<Parent> parents,
                        LocalDate printedOn) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Admission receipt - " + studentName);
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PdfText text = new PdfText(document);
            float right = WIDTH - MARGIN;
            float textWidth = right - MARGIN;

            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                // The school's header.
                float top = HEIGHT - MARGIN;
                float headerLeft = MARGIN;
                PDImageXObject logo = logo(document, school.logo());
                if (logo != null) {
                    float box = 58;
                    float scale = Math.min(box / logo.getWidth(), box / logo.getHeight());
                    content.drawImage(logo, MARGIN, top - box + (box - logo.getHeight() * scale) / 2,
                            logo.getWidth() * scale, logo.getHeight() * scale);
                    headerLeft = MARGIN + box + 14;
                }
                float headerWidth = right - headerLeft;
                PdfText.Lines name = text.layout(school.name(), headerWidth, 18, 12, true);
                float y = text.draw(content, name, headerLeft, top - 18, headerWidth, name.size() + 3, true, INK);
                for (String line : new String[] {school.address(), school.contact()}) {
                    if (line != null) {
                        y -= 15;
                        text.drawFitted(content, line, headerLeft, y, headerWidth, 10, 8, false, MUTED);
                    }
                }
                y = Math.min(y, top - 58) - 16;
                content.setStrokingColor(BRAND);
                content.setLineWidth(1.5f);
                content.moveTo(MARGIN, y);
                content.lineTo(right, y);
                content.stroke();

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

                text.draw(content, "Printed on " + day(printedOn), MARGIN, MARGIN - 4, 9, false, MUTED);
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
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

    private static PDImageXObject logo(PDDocument document, byte[] bytes) throws IOException {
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

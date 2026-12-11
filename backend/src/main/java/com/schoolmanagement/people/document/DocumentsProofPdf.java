package com.schoolmanagement.people.document;

import com.schoolmanagement.common.pdf.PdfLetterhead;
import com.schoolmanagement.common.pdf.PdfText;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * The family's proof of the documents the school received (owner, 2026-11-06), on the shared letterhead and
 * watermark: the student, then each document on the school's list with its state (received, as an original
 * or a copy, the day and who received it; returned; or "Not received yet"). Never a document's number.
 */
final class DocumentsProofPdf {

    /** One line of the student's details. */
    record Detail(String label, String value) {
    }

    /** One document as the proof lists it. */
    record Line(String name, String state, String kind, String receivedOn, String receivedBy, String returnedOn) {
    }

    private static final float MARGIN = 50;
    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final Color INK = PdfLetterhead.INK;
    private static final Color MUTED = PdfLetterhead.MUTED;
    private static final Color RULE = PdfLetterhead.RULE;

    /** Column left edges and widths: document, state, kind, received on, received by, returned on. */
    private static final float[] X = {MARGIN, MARGIN + 150, MARGIN + 238, MARGIN + 290, MARGIN + 360, MARGIN + 445};
    private static final float[] W = {146, 84, 48, 66, 82, 50};

    private DocumentsProofPdf() {
    }

    static byte[] write(PdfLetterhead.Head school, String studentName, List<Detail> details, List<Line> lines) {
        return write(school, studentName, details, lines,
                "The school has received the documents marked below for this student.",
                // A parent copy and a school copy (owner, 2026-12-11), like the admission form.
                List.of("Parent copy", "School copy"));
    }

    /** The same receipt with its own first line (a staff member's, owner 2026-11-07). */
    static byte[] write(PdfLetterhead.Head school, String studentName, List<Detail> details, List<Line> lines,
                        String intro) {
        return write(school, studentName, details, lines, intro, java.util.Collections.singletonList(null));
    }

    /** The receipt once per copy, each starting on a new page marked with its copy; a null copy is unmarked. */
    static byte[] write(PdfLetterhead.Head school, String studentName, List<Detail> details, List<Line> lines,
                        String intro, List<String> copies) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Documents received - " + studentName);
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            PdfLetterhead.Images images = PdfLetterhead.images(document, school);
            float right = WIDTH - MARGIN;

            for (String copy : copies) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDPageContentStream content = new PDPageContentStream(document, page);
            PdfLetterhead.watermark(text, content, school, images, PDRectangle.A4);
            if (copy != null) {
                String mark = copy.toUpperCase(java.util.Locale.ROOT);
                text.draw(content, mark, right - text.width(mark, 8.5f, true), HEIGHT - MARGIN + 12, 8.5f, true, MUTED);
            }
            float y = PdfLetterhead.draw(text, content, school, images, MARGIN, right, HEIGHT - MARGIN);

            y -= 32;
            centred(text, content, "Documents received", y, 17, true, INK);
            y -= 20;
            centred(text, content, intro, y, 9.5f, false, MUTED);

            // The student.
            y -= 28;
            for (Detail detail : details) {
                text.draw(content, detail.label(), MARGIN, y, 10, false, MUTED);
                text.drawFitted(content, detail.value(), MARGIN + 140, y, right - MARGIN - 140, 11, 8, true, INK);
                y -= 18;
            }

            // The documents.
            y -= 12;
            String[] heads = {"Document", "Status", "Kind", "Received on", "Received by", "Returned"};
            for (int c = 0; c < heads.length; c++) {
                text.drawFitted(content, heads[c], X[c], y, W[c], 9, 7, true, INK);
            }
            y -= 7;
            rule(content, y, right, PdfLetterhead.ACCENT, 0.8f);
            for (Line line : lines) {
                if (y < MARGIN + 130) {
                    content.close();
                    page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    content = new PDPageContentStream(document, page);
                    PdfLetterhead.watermark(text, content, school, images, PDRectangle.A4);
                    y = HEIGHT - MARGIN;
                }
                y -= 17;
                boolean missing = line.receivedOn() == null;
                String[] cells = {line.name(), line.state(), line.kind(), line.receivedOn(), line.receivedBy(), line.returnedOn()};
                for (int c = 0; c < cells.length; c++) {
                    if (cells[c] != null) {
                        text.drawFitted(content, cells[c], X[c], y, W[c], 9.5f, 7, c == 0, missing && c == 1 ? MUTED : INK);
                    }
                }
                y -= 6;
                rule(content, y, right, RULE, 0.5f);
            }

            // The office's signature and the seal, as on the admission receipt.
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
            content.close();
            }

            int pages = document.getNumberOfPages();
            for (int i = 0; i < pages; i++) {
                try (PDPageContentStream foot = new PDPageContentStream(document, document.getPage(i),
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    PdfLetterhead.footer(text, foot, school, MARGIN, right, MARGIN - 18, i + 1, pages);
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void rule(PDPageContentStream content, float y, float right, Color color, float width) throws IOException {
        content.setStrokingColor(color);
        content.setLineWidth(width);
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

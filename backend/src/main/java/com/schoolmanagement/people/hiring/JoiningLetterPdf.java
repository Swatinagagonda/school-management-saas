package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.pdf.PdfLetterhead;
import com.schoolmanagement.common.pdf.PdfText;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import static com.schoolmanagement.people.hiring.OfferLetterPdf.DAY;
import static com.schoolmanagement.people.hiring.OfferLetterPdf.LEAD;
import static com.schoolmanagement.people.hiring.OfferLetterPdf.MARGIN;
import static com.schoolmanagement.people.hiring.OfferLetterPdf.SIZE;

/**
 * The joining letter (owner, 2026-12-16, step H4): A4 on the school's letterhead and watermark, in our own words. The
 * serial and the date; "JOINING LETTER"; to the staff member with their employee number; that they have joined as their
 * designation on their joining date; the optional lines (reporting to, working hours) and a few general lines, with the
 * note as the last; the principal's signature. No pay. Printed from what the letter kept (the employee number never
 * changes), so a reprint is the same letter. Kannada and Devanagari names are shaped. No Aadhaar, no QR code.
 */
final class JoiningLetterPdf {

    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final Color INK = PdfLetterhead.INK;
    private static final Color MUTED = PdfLetterhead.MUTED;

    private JoiningLetterPdf() {
    }

    static byte[] write(PdfLetterhead.Head school, byte[] signature, HiringLetter letter, String employeeNumber) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Joining letter " + letter.getSerial());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            PdfLetterhead.Images images = PdfLetterhead.images(document, school);
            PDImageXObject sign = OfferLetterPdf.signature(document, signature);
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            float right = WIDTH - MARGIN;
            float width = right - MARGIN;
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                PdfLetterhead.watermark(text, content, school, images, PDRectangle.A4);
                float y = PdfLetterhead.draw(text, content, school, images, MARGIN, right, HEIGHT - MARGIN) - 22;

                text.draw(content, "Ref. No.: " + letter.getSerial(), MARGIN, y, 10, true, INK);
                String date = "Date: " + DAY.format(letter.getIssuedOn());
                text.draw(content, date, right - text.width(date, 10, true), y, 10, true, INK);

                y -= 26;
                String heading = "JOINING LETTER";
                text.draw(content, heading, (WIDTH - text.width(heading, 13, true)) / 2, y, 13, true, INK);
                OfferLetterPdf.rule(content, WIDTH / 2 - 60, WIDTH / 2 + 60, y - 6);

                y -= 24;
                text.draw(content, "To,", MARGIN, y, SIZE, false, INK);
                y -= 15;
                PdfText.Lines name = text.layout(letter.getPersonName(), width, 11.5f, 9, true);
                for (String line : name.lines()) {
                    text.draw(content, line, MARGIN, y, name.size(), true, INK);
                    y -= name.size() + 4;
                }
                if (employeeNumber != null) {
                    text.draw(content, "Employee No.: " + employeeNumber, MARGIN, y, SIZE, false, INK);
                    y -= LEAD;
                }

                y -= 6;
                for (String line : OfferLetterPdf.wrap(text, "Subject: Joining as " + letter.getPost(), width, SIZE, true)) {
                    text.draw(content, line, MARGIN, y, SIZE, true, INK);
                    y -= LEAD;
                }

                y -= 4;
                y = OfferLetterPdf.paragraph(text, content, "Dear " + letter.getPersonName() + ",", y, width);
                y -= 4;
                y = OfferLetterPdf.paragraph(text, content, "This is to confirm that you have joined " + school.name()
                        + " as " + letter.getPost() + " on " + DAY.format(letter.getJoiningOn()) + "."
                        + (employeeNumber == null ? "" : " Your employee number is " + employeeNumber
                        + "; please quote it in your letters to the school."), y, width);

                // The details.
                y -= 8;
                List<String[]> rows = new ArrayList<>();
                rows.add(new String[] {"Name", letter.getPersonName()});
                if (employeeNumber != null) {
                    rows.add(new String[] {"Employee number", employeeNumber});
                }
                rows.add(new String[] {"Designation", letter.getPost()});
                rows.add(new String[] {"Date of joining", DAY.format(letter.getJoiningOn())});
                if (letter.getReportingTo() != null) {
                    rows.add(new String[] {"Reporting to", letter.getReportingTo()});
                }
                if (letter.getWorkingHours() != null) {
                    rows.add(new String[] {"Working hours", letter.getWorkingHours()});
                }
                OfferLetterPdf.rule(content, MARGIN, right, y + 12);
                for (String[] row : rows) {
                    text.draw(content, row[0], MARGIN + 6, y, 10, false, MUTED);
                    text.drawFitted(content, row[1], MARGIN + 160, y, width - 166, 10, 7, true, INK);
                    y -= 6;
                    OfferLetterPdf.rule(content, MARGIN, right, y);
                    y -= 11.5f;
                }

                y -= 4;
                text.draw(content, "Please note", MARGIN, y, SIZE, true, INK);
                y -= LEAD;
                List<String> lines = new ArrayList<>();
                lines.add("Please follow the rules, policies and code of conduct of the school, including those for the "
                        + "safety and well-being of students.");
                lines.add("Please let the school office know of any change in your address or phone number.");
                if (letter.getNote() != null) {
                    lines.add(letter.getNote());
                }
                int n = 1;
                for (String line : lines) {
                    y = OfferLetterPdf.numbered(text, content, n++, line, y, width);
                }

                y -= 6;
                y = OfferLetterPdf.paragraph(text, content, "We welcome you to the school and wish you every success in "
                        + "your work with us.", y, width);

                y -= 10;
                text.draw(content, "Yours sincerely,", MARGIN, y, SIZE, false, INK);
                if (sign != null) {
                    float h = 32;
                    float w = Math.min(160, h * sign.getWidth() / (float) sign.getHeight());
                    content.drawImage(sign, MARGIN, y - 6 - h, w, h);
                }
                y -= 42;
                text.draw(content, "Principal", MARGIN, y, SIZE, true, INK);
                y -= 13;
                text.drawFitted(content, school.name(), MARGIN, y, width, 10, 8, false, INK);
            }
            try (PDPageContentStream foot = new PDPageContentStream(document, page,
                    PDPageContentStream.AppendMode.APPEND, true, true)) {
                PdfLetterhead.footer(text, foot, school, MARGIN, right, MARGIN - 18, 1, 1);
                String by = "Issued by " + letter.getIssuedBy();
                text.drawFitted(foot, by, right - Math.min(220, text.width(by, 8, false)), MARGIN - 30, 220, 8, 6.5f, false, MUTED);
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

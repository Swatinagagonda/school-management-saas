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
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

import static com.schoolmanagement.people.hiring.OfferLetterPdf.DAY;
import static com.schoolmanagement.people.hiring.OfferLetterPdf.MARGIN;
import static com.schoolmanagement.people.hiring.OfferLetterPdf.SIZE;

/**
 * The experience certificate (owner, 2026-12-16, step H5): A4 on the school's letterhead and watermark, in our own
 * words. The serial and the date; "EXPERIENCE CERTIFICATE"; "TO WHOM IT MAY CONCERN"; that the person "is working with
 * us ... since ..." or "worked with us ... from ... to ...", with how long; a details table; the school's one optional
 * line; the principal's signature. No reason for leaving and no judgement of the person unless the school typed one;
 * no pay. From what the letter kept, so a reprint is the same. Kannada and Devanagari names shaped. No QR code.
 */
final class ExperienceCertificatePdf {

    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final Color INK = PdfLetterhead.INK;
    private static final Color MUTED = PdfLetterhead.MUTED;

    private ExperienceCertificatePdf() {
    }

    static byte[] write(PdfLetterhead.Head school, byte[] signature, HiringLetter letter, String employeeNumber) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Experience certificate " + letter.getSerial());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            PdfLetterhead.Images images = PdfLetterhead.images(document, school);
            PDImageXObject sign = OfferLetterPdf.signature(document, signature);
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            float right = WIDTH - MARGIN;
            float width = right - MARGIN;
            boolean left = letter.getLeftOn() != null;
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                PdfLetterhead.watermark(text, content, school, images, PDRectangle.A4);
                float y = PdfLetterhead.draw(text, content, school, images, MARGIN, right, HEIGHT - MARGIN) - 22;

                text.draw(content, "Ref. No.: " + letter.getSerial(), MARGIN, y, 10, true, INK);
                String date = "Date: " + DAY.format(letter.getIssuedOn());
                text.draw(content, date, right - text.width(date, 10, true), y, 10, true, INK);

                y -= 40;
                String heading = "EXPERIENCE CERTIFICATE";
                text.draw(content, heading, (WIDTH - text.width(heading, 14, true)) / 2, y, 14, true, INK);
                OfferLetterPdf.rule(content, WIDTH / 2 - 90, WIDTH / 2 + 90, y - 7);
                y -= 36;
                String whom = "TO WHOM IT MAY CONCERN";
                text.draw(content, whom, (WIDTH - text.width(whom, 10.5f, true)) / 2, y, 10.5f, true, INK);

                y -= 32;
                String who = letter.getPersonName() + (employeeNumber == null ? "" : " (Employee No. " + employeeNumber + ")");
                String body = left
                        ? "This is to certify that " + who + " worked with " + school.name() + " as " + letter.getPost()
                        + " from " + DAY.format(letter.getJoiningOn()) + " to " + DAY.format(letter.getLeftOn())
                        + ", a period of " + span(letter.getJoiningOn(), letter.getLeftOn()) + "."
                        : "This is to certify that " + who + " is working with " + school.name() + " as "
                        + letter.getPost() + " since " + DAY.format(letter.getJoiningOn()) + ", a period of "
                        + span(letter.getJoiningOn(), letter.getIssuedOn()) + " as on the date of this certificate.";
                y = OfferLetterPdf.paragraph(text, content, body, y, width);

                // The details.
                y -= 14;
                List<String[]> rows = new ArrayList<>();
                rows.add(new String[] {"Name", letter.getPersonName()});
                if (employeeNumber != null) {
                    rows.add(new String[] {"Employee number", employeeNumber});
                }
                rows.add(new String[] {"Designation", letter.getPost()});
                rows.add(new String[] {"Date of joining", DAY.format(letter.getJoiningOn())});
                rows.add(new String[] {left ? "Last working day" : "Working with us", left ? DAY.format(letter.getLeftOn()) : "Yes, as on " + DAY.format(letter.getIssuedOn())});
                OfferLetterPdf.rule(content, MARGIN, right, y + 12);
                for (String[] row : rows) {
                    text.draw(content, row[0], MARGIN + 6, y, 10, false, MUTED);
                    text.drawFitted(content, row[1], MARGIN + 160, y, width - 166, 10, 7, true, INK);
                    y -= 6;
                    OfferLetterPdf.rule(content, MARGIN, right, y);
                    y -= 11.5f;
                }

                if (letter.getNote() != null) {
                    y -= 10;
                    y = OfferLetterPdf.paragraph(text, content, letter.getNote(), y, width);
                }
                y -= 10;
                y = OfferLetterPdf.paragraph(text, content, "We wish them every success.", y, width);

                y -= 26;
                if (sign != null) {
                    float h = 34;
                    float w = Math.min(160, h * sign.getWidth() / (float) sign.getHeight());
                    content.drawImage(sign, MARGIN, y - h + 10, w, h);
                }
                y -= 34;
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

    /** "2 years and 3 months", counting the last day; "less than a month" under one month. */
    static String span(LocalDate from, LocalDate to) {
        Period p = Period.between(from, to.plusDays(1));
        int years = p.getYears();
        int months = p.getMonths();
        if (years == 0 && months == 0) {
            return "less than a month";
        }
        String y = years == 0 ? "" : years + (years == 1 ? " year" : " years");
        String m = months == 0 ? "" : months + (months == 1 ? " month" : " months");
        return y.isEmpty() ? m : m.isEmpty() ? y : y + " and " + m;
    }
}

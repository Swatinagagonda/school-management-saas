package com.schoolmanagement.people.hiring;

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
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * The offer letter (owner, 2026-12-16, step H2; fuller wording the same day): A4 on the school's letterhead and
 * watermark, in our own words. The serial and the date; "OFFER OF APPOINTMENT"; to the candidate; the post, the proposed
 * joining date and the pay (in figures and in words); the optional lines (reporting to, probation, working hours); a few
 * general terms, numbered, with the note as the last; the principal's signature; and an acceptance for the candidate to
 * sign and return. No notice period or other promise the school did not type. Printed from what the letter kept, so a reprint is
 * the same letter. Kannada and Devanagari names are shaped by {@link PdfText}. No Aadhaar, no QR code.
 */
final class OfferLetterPdf {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final float MARGIN = 56;
    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final Color INK = PdfLetterhead.INK;
    private static final Color MUTED = PdfLetterhead.MUTED;
    private static final Color RULE = PdfLetterhead.RULE;
    /** The body text: a little smaller than a typed letter's, so the whole offer and the acceptance fit one page. */
    private static final float SIZE = 10f;
    private static final float LEAD = 13.4f;

    private OfferLetterPdf() {
    }

    static byte[] write(PdfLetterhead.Head school, byte[] signature, HiringLetter letter) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Offer letter " + letter.getSerial());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            PdfLetterhead.Images images = PdfLetterhead.images(document, school);
            PDImageXObject sign = signature(document, signature);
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

                // The heading.
                y -= 26;
                String heading = "OFFER OF APPOINTMENT";
                text.draw(content, heading, (WIDTH - text.width(heading, 13, true)) / 2, y, 13, true, INK);
                rule(content, WIDTH / 2 - 70, WIDTH / 2 + 70, y - 6);

                y -= 24;
                text.draw(content, "To,", MARGIN, y, SIZE, false, INK);
                y -= 15;
                PdfText.Lines name = text.layout(letter.getPersonName(), width, 11.5f, 9, true);
                for (String line : name.lines()) {
                    text.draw(content, line, MARGIN, y, name.size(), true, INK);
                    y -= name.size() + 4;
                }

                y -= 6;
                for (String line : wrap(text, "Subject: Offer of appointment for the post of " + letter.getPost(), width, SIZE, true)) {
                    text.draw(content, line, MARGIN, y, SIZE, true, INK);
                    y -= LEAD;
                }

                y -= 4;
                y = paragraph(text, content, "Dear " + letter.getPersonName() + ",", y, width);
                y -= 4;
                y = paragraph(text, content, "With reference to your application and the interview held with you, we are "
                        + "pleased to offer you the post of " + letter.getPost() + " at " + school.name() + ", on the terms "
                        + "set out below.", y, width);

                // The details.
                y -= 8;
                List<String[]> rows = new ArrayList<>();
                rows.add(new String[] {"Post", letter.getPost()});
                rows.add(new String[] {"Proposed date of joining", DAY.format(letter.getJoiningOn())});
                if (letter.getPay() != null) {
                    rows.add(new String[] {"Pay (a month)", rupees(letter.getPay()) + "  (" + RupeesInWords.of(letter.getPay()) + ")"});
                }
                if (letter.getReportingTo() != null) {
                    rows.add(new String[] {"Reporting to", letter.getReportingTo()});
                }
                if (letter.getProbation() != null) {
                    rows.add(new String[] {"Probation period", letter.getProbation()});
                }
                if (letter.getWorkingHours() != null) {
                    rows.add(new String[] {"Working hours", letter.getWorkingHours()});
                }
                rule(content, MARGIN, right, y + 12);
                for (String[] row : rows) {
                    text.draw(content, row[0], MARGIN + 6, y, 10, false, MUTED);
                    text.drawFitted(content, row[1], MARGIN + 160, y, width - 166, 10, 7, true, INK);
                    y -= 6;
                    rule(content, MARGIN, right, y);
                    y -= 11.5f;
                }

                // The terms: general ones only, in our own words.
                y -= 4;
                text.draw(content, "Terms of the offer", MARGIN, y, SIZE, true, INK);
                y -= LEAD;
                List<String> terms = new ArrayList<>();
                terms.add("Your appointment will take effect from the day you report for duty, on or before the proposed "
                        + "date of joining.");
                if (letter.getProbation() != null) {
                    terms.add("You will be on probation for " + letter.getProbation() + ". On its satisfactory completion, "
                            + "your appointment will be confirmed in writing.");
                }
                if (letter.getPay() != null) {
                    terms.add("The pay above is for each month and is paid monthly, less any deductions required by law.");
                }
                terms.add("You will follow the rules, policies and code of conduct of the school, including those for the "
                        + "safety and well-being of students.");
                terms.add("This offer is subject to the verification of your certificates and references.");
                int n = 1;
                for (String term : terms) {
                    y = numbered(text, content, n++, term, y, width);
                }
                if (letter.getNote() != null) {
                    y = numbered(text, content, n, letter.getNote(), y, width);
                }

                y -= 6;
                y = paragraph(text, content, "Please sign and return a copy of this letter as your acceptance on or before "
                        + DAY.format(letter.getJoiningOn()) + ". On joining, please bring the original certificates of your "
                        + "qualifications and experience, with a copy of each.", y, width);
                y -= 2;
                y = paragraph(text, content, "We congratulate you and look forward to welcoming you to the school.", y, width);

                // The signature.
                y -= 8;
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

                // The acceptance, for the candidate to sign and return: just above the footer, or on a page of its own
                // when the letter is long.
                float a = MARGIN + 72;
                if (y - 36 < a) {
                    PDPage more = new PDPage(PDRectangle.A4);
                    document.addPage(more);
                    try (PDPageContentStream next = new PDPageContentStream(document, more)) {
                        accept(text, next, letter, HEIGHT - MARGIN - 20, right, width);
                    }
                } else {
                    accept(text, content, letter, a, right, width);
                }
            }
            for (int p = 0; p < document.getNumberOfPages(); p++) {
                PDPage pg = document.getPage(p);
                try (PDPageContentStream foot = new PDPageContentStream(document, pg,
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    PdfLetterhead.footer(text, foot, school, MARGIN, right, MARGIN - 18, p + 1, document.getNumberOfPages());
                    String by = "Issued by " + letter.getIssuedBy();
                    text.drawFitted(foot, by, right - Math.min(220, text.width(by, 8, false)), MARGIN - 30, 220, 8, 6.5f, false, MUTED);
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** "ACCEPTANCE": the sentence, and lines for the candidate's signature, name and date. */
    private static void accept(PdfText text, PDPageContentStream content, HiringLetter letter, float a, float right,
                               float width) throws IOException {
        {
                content.setStrokingColor(MUTED);
                content.setLineWidth(0.6f);
                content.setLineDashPattern(new float[] {3, 3}, 0);
                content.moveTo(MARGIN, a + 18);
                content.lineTo(right, a + 18);
                content.stroke();
                content.setLineDashPattern(new float[] {}, 0);
                text.draw(content, "ACCEPTANCE", MARGIN, a, 10, true, INK);
                a -= 15;
                text.drawFitted(content, "I accept the offer of appointment for the post of " + letter.getPost()
                        + " (Ref. No. " + letter.getSerial() + ") on the terms stated above.", MARGIN, a, width, 10, 7.5f, false, INK);
                a -= 30;
                float third = width / 3;
                for (String label : new String[] {"Signature", "Name", "Date"}) {
                    int i = label.equals("Signature") ? 0 : label.equals("Name") ? 1 : 2;
                    float x = MARGIN + i * third;
                    rule(content, x, x + third - 18, a);
                    text.draw(content, label, x, a - 12, 9, false, MUTED);
                }
        }
    }

    /** "Rs. 45,000.00", grouped the Indian way. */
    static String rupees(BigDecimal amount) {
        String plain = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        String whole = plain.substring(0, plain.indexOf('.'));
        String paise = plain.substring(plain.indexOf('.'));
        // The last three digits, then twos: 1,23,45,678 (the JDK's en-IN format groups by threes).
        StringBuilder grouped = new StringBuilder();
        int end = whole.length();
        int start = Math.max(0, end - 3);
        grouped.insert(0, whole.substring(start, end));
        end = start;
        while (end > 0) {
            start = Math.max(0, end - 2);
            grouped.insert(0, whole.substring(start, end) + ",");
            end = start;
        }
        return "Rs. " + grouped + paise;
    }

    private static float paragraph(PdfText text, PDPageContentStream content, String words, float y, float width)
            throws IOException {
        for (String line : wrap(text, words, width, SIZE, false)) {
            text.draw(content, line, MARGIN, y, SIZE, false, INK);
            y -= LEAD;
        }
        return y;
    }

    /** "1." and the words beside it, the lines after the first lined up under the words. */
    private static float numbered(PdfText text, PDPageContentStream content, int n, String words, float y, float width)
            throws IOException {
        text.draw(content, n + ".", MARGIN + 4, y, SIZE, false, INK);
        for (String line : wrap(text, words, width - 22, SIZE, false)) {
            text.draw(content, line, MARGIN + 22, y, SIZE, false, INK);
            y -= LEAD;
        }
        return y - 1;
    }

    /** Words on as many lines as they need, broken between words. */
    private static List<String> wrap(PdfText text, String words, float max, float size, boolean bold) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : words.strip().split("\\s+")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (line.isEmpty() || text.width(longer, size, bold) <= max) {
                line.setLength(0);
                line.append(longer);
            } else {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            }
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    private static void rule(PDPageContentStream content, float left, float right, float y) throws IOException {
        content.setStrokingColor(RULE);
        content.setLineWidth(0.6f);
        content.moveTo(left, y);
        content.lineTo(right, y);
        content.stroke();
    }

    private static PDImageXObject signature(PDDocument document, byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            return image == null ? null : LosslessFactory.createFromImage(document, image);
        } catch (IOException | RuntimeException e) {
            // A signature that cannot be read leaves the space to sign in, never a broken letter.
            return null;
        }
    }
}

package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.pdf.PdfLetterhead;
import com.schoolmanagement.common.pdf.PdfText;
import com.schoolmanagement.common.storage.SignatureInk;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.util.Matrix;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Student ID cards on A4: nine to a page, three across and three down, each
 * a standing bank card (54 x 85.6 mm). The thin border round each card is
 * where to cut.
 *
 * <p>The look comes from an {@link IdCardTemplate}; today the owner's
 * sample (2026-10-30): a navy band with the school's logo in its top right
 * corner and the school's name in capitals, address and phone beside it; a
 * navy strip down the left carrying the session, edged by a green and a
 * yellow curve; "IDENTITY CARD"; the photo large in the middle with the
 * child's name under it; the details as "LABEL : value"; and the
 * principal's signature, when the school has uploaded one, above "Principal".
 *
 * <p>What a card shows is the owner's decision (2026-10-30): the school's
 * logo, name, address and phone; the child's photo, name, class and section,
 * roll number and blood group; how long it is valid; the principal's
 * signature. Nothing else -- no date of birth, admission number or parent's
 * details -- since a lost card is read by strangers.
 */
final class IdCardPdf {

    /** What the card needs from the school. */
    record School(String name, String address, String phone, byte[] logo, byte[] signature,
                  String session, LocalDate validTill, byte[] picture, byte[] backPicture) {

        /** Without a back picture (2026-12-06). */
        School(String name, String address, String phone, byte[] logo, byte[] signature, String session,
               LocalDate validTill, byte[] picture) {
            this(name, address, phone, logo, signature, session, validTill, picture, null);
        }

        /** Without the school's own card picture. */
        School(String name, String address, String phone, byte[] logo, byte[] signature, String session,
               LocalDate validTill) {
            this(name, address, phone, logo, signature, session, validTill, null);
        }
    }

    /**
     * What one card needs: a child's or a member of staff's.
     *
     * @param subtitle a member of staff's designation, in bold under the name; null for a child
     * @param details  the values the template's details are filled from
     * @param staff    a staff card: the staff details, and the STAFF strip along the bottom
     * @param qr       what the QR code in the bottom left corner holds -- a staff card's link
     *                 to the verify page; null for no code. Student cards never have one.
     */
    record Card(String name, String subtitle, Map<IdCardTemplate.Field, String> details, byte[] photo, boolean staff,
                String qr) {

        Card {
            details = details == null ? Map.of() : Map.copyOf(details);
        }

        Card(String name, String subtitle, Map<IdCardTemplate.Field, String> details, byte[] photo, boolean staff) {
            this(name, subtitle, details, photo, staff, null);
        }

        /** A child's card. */
        Card(String name, String classAndSection, String rollNumber, String bloodGroup, byte[] photo) {
            this(name, null, present(Map.of(
                    IdCardTemplate.Field.CLASS_SECTION, Optional.ofNullable(classAndSection),
                    IdCardTemplate.Field.ROLL_NUMBER, Optional.ofNullable(rollNumber),
                    IdCardTemplate.Field.BLOOD_GROUP, Optional.ofNullable(bloodGroup))), photo, false);
        }

        /** A member of staff's card, without a code. */
        static Card staff(String name, String designation, Map<IdCardTemplate.Field, Optional<String>> details,
                          byte[] photo) {
            return staff(name, designation, details, photo, null);
        }

        /** A member of staff's card, with the QR code that opens the verify page. */
        static Card staff(String name, String designation, Map<IdCardTemplate.Field, Optional<String>> details,
                          byte[] photo, String qr) {
            return new Card(name, designation, present(details), photo, true, qr);
        }

        private static Map<IdCardTemplate.Field, String> present(Map<IdCardTemplate.Field, Optional<String>> values) {
            Map<IdCardTemplate.Field, String> present = new EnumMap<>(IdCardTemplate.Field.class);
            values.forEach((field, value) -> value.filter(v -> !v.isBlank()).ifPresent(v -> present.put(field, v)));
            return present;
        }
    }

    private static final float MM = 72f / 25.4f;
    static final float WIDTH = 53.98f * MM;
    static final float HEIGHT = 85.6f * MM;
    static final int ACROSS = 3;
    static final int DOWN = 3;
    static final int PER_PAGE = ACROSS * DOWN;
    /** The gap between cards on a sheet (2026-12-06): room to cut, with cut marks at each corner. */
    static final float GAP = 2 * MM;
    /** How far a cut mark starts from the card, and how long it is: it stays within the gap. */
    private static final float MARK_OFFSET = 0.4f * MM;
    private static final float MARK_LENGTH = 1.5f * MM;

    /** The first card's left edge on a sheet of {@code across} cards {@code w} wide, gaps between. */
    static float sheetLeft(int across, float w) {
        return (PDRectangle.A4.getWidth() - (across * w + (across - 1) * GAP)) / 2;
    }

    /** The first row's top edge, in points from the sheet's top, for {@code down} rows {@code h} tall. */
    static float sheetTop(int down, float h) {
        return (PDRectangle.A4.getHeight() - (down * h + (down - 1) * GAP)) / 2;
    }

    /**
     * Cut marks at a card's four corners (2026-12-06): short lines along each edge's line, just outside the card, so
     * the card can be cut exactly and nothing is printed on it.
     */
    static void cutMarks(PDPageContentStream page, float x, float y, float w, float h) throws IOException {
        page.setStrokingColor(CUT);
        page.setLineWidth(0.3f);
        for (float cx : new float[] {x, x + w}) {
            for (float cy : new float[] {y, y + h}) {
                float out = cx == x ? -1 : 1;
                float up = cy == y ? -1 : 1;
                page.moveTo(cx + out * MARK_OFFSET, cy);
                page.lineTo(cx + out * (MARK_OFFSET + MARK_LENGTH), cy);
                page.moveTo(cx, cy + up * MARK_OFFSET);
                page.lineTo(cx, cy + up * (MARK_OFFSET + MARK_LENGTH));
            }
        }
        page.stroke();
    }

    private static final float HEADER = 48;
    private static final float LOGO = 34;
    private static final float STRIP = 14;
    private static final float CONTENT_LEFT = 22;
    private static final float RIGHT = 6;
    private static final float ROW = 9.5f;
    /** The designation's line under a member of staff's name. */
    private static final float SUBTITLE = 9f;
    /** A staff card's rows: a little closer, to fit five details and the strip. */
    private static final float STAFF_ROW = 8.5f;
    /** The solid strip along a staff card's bottom, with STAFF across it. */
    private static final float STAFF_STRIP = 20;
    /** The QR code's white square: 40 pt (14 mm), its left edge, and its foot inside the strip. */
    private static final float QR_SIZE = 40;
    private static final float QR_LEFT = 5;
    private static final float QR_BOTTOM = 3;
    /** Passport shape: width over height. */
    private static final float PHOTO_RATIO = 0.8f;

    private static final Color INK = new Color(17, 24, 39);
    private static final Color MUTED = new Color(75, 85, 99);
    private static final Color CUT = new Color(190, 195, 205);
    private static final Color HEADER_SOFT = new Color(214, 226, 243);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private IdCardPdf() {
    }

    /** In the default design, Classic navy. */
    static byte[] write(School school, List<Card> cards) {
        return write(IdCardTemplate.CLASSIC, school, cards);
    }

    /** Classic cards for a PVC card printer (owner, 2026-12-11): one card to a page exactly the card's size. */
    static byte[] pvc(IdCardTemplate design, School school, List<Card> cards) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("ID cards - " + school.name());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            PDImageXObject logo = picture(document, school.logo(), 240, false);
            PDImageXObject signature = picture(document, school.signature(), 300, true);
            for (Card card : cards) {
                PDPage page = new PDPage(new PDRectangle(WIDTH, HEIGHT));
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    card(document, content, text, design, school, logo, signature, card, 0, 0);
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static byte[] write(IdCardTemplate design, School school, List<Card> cards) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Student ID cards - " + school.name());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            // One copy of the logo and the signature, however many cards show them.
            PDImageXObject logo = picture(document, school.logo(), 240, false);
            // Ink only, also for a signature uploaded before signatures were cleaned.
            PDImageXObject signature = picture(document, school.signature(), 300, true);

            for (int first = 0; first < cards.size(); first += PER_PAGE) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                float left = sheetLeft(ACROSS, WIDTH);
                float top = PDRectangle.A4.getHeight() - sheetTop(DOWN, HEIGHT);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    for (int i = first; i < Math.min(first + PER_PAGE, cards.size()); i++) {
                        int slot = i - first;
                        float x = left + (slot % ACROSS) * (WIDTH + GAP);
                        float y = top - (slot / ACROSS) * (HEIGHT + GAP) - HEIGHT;
                        card(document, content, text, design, school, logo, signature, cards.get(i), x, y);
                        cutMarks(content, x, y, WIDTH, HEIGHT);
                    }
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One card with its bottom-left corner at (x, y), drawn as the template says. */
    private static void card(PDDocument document, PDPageContentStream page, PdfText text, IdCardTemplate design,
                             School school, PDImageXObject logo, PDImageXObject signature, Card card,
                             float x, float y) throws IOException {
        float right = x + WIDTH;
        float top = y + HEIGHT;

        // The band: the logo in a top corner on white, the school's details beside it.
        boolean logoRight = design.logo() == IdCardTemplate.LogoPosition.HEADER_RIGHT;
        // A wide logo gets a wider white plate, up to twice as wide as high (owner, 2026-11-07).
        float logoWidth = logo == null ? LOGO
                : 5 + Math.min(PdfLetterhead.wideLogoWidth(LOGO - 5, logo.getWidth(), logo.getHeight()), 2 * LOGO - 5);
        float logoLeft = logoRight ? right - 6 - logoWidth : x + 6;
        float textLeft = logo == null ? x + 8 : logoRight ? x + 8 : logoLeft + logoWidth + 6;
        float textRight = logo == null ? right - 8 : logoRight ? logoLeft - 6 : right - 8;
        float textWidth = textRight - textLeft;
        PdfText.Lines name = text.layout(school.name().toUpperCase(Locale.ROOT), textWidth, 9.5f, 6, true, 3);
        PdfText.Lines address = school.address() == null ? null
                : text.layout(school.address(), textWidth, 5.3f, 4.6f, false, 2);
        float nameStep = name.size() + 2;
        float smallStep = 6.8f;
        float block = name.size() + (name.lines().size() - 1) * nameStep
                + (address == null ? 0 : 3 + address.lines().size() * smallStep)
                + (school.phone() == null ? 0 : smallStep);
        // A long name or address makes the band a little deeper.
        float header = Math.max(HEADER, Math.max(block, logo == null ? 0 : LOGO) + 12);
        float bodyTop = top - header;

        // The body, the band, and the strip down the left with its two curves.
        fill(page, design.body(), x, y, WIDTH, HEIGHT - header);
        fill(page, design.brand(), x, bodyTop, WIDTH, header);
        page.setNonStrokingColor(design.brand());
        strip(page, x, y, bodyTop, 0);
        page.fill();
        page.setLineWidth(2.4f);
        page.setStrokingColor(design.accent());
        stripEdge(page, x, y, bodyTop, 1.4f);
        page.stroke();
        page.setStrokingColor(design.accent2());
        page.setLineWidth(1.4f);
        stripEdge(page, x, y, bodyTop, 3.6f);
        page.stroke();

        if (logo != null) {
            float logoY = top - header / 2 - LOGO / 2;
            roundedRect(page, logoLeft, logoY, logoWidth, LOGO, 5);
            page.setNonStrokingColor(Color.WHITE);
            page.fill();
            drawContained(page, logo, logoLeft + 2.5f, logoY + 2.5f, logoWidth - 5, LOGO - 5);
        }
        float line = top - (header - block) / 2 - name.size() * 0.8f;
        for (String part : name.lines()) {
            text.drawFitted(page, part, textLeft, line, textWidth, name.size(), 5, true, Color.WHITE);
            line -= nameStep;
        }
        line += nameStep - smallStep - 3;
        if (address != null) {
            for (String part : address.lines()) {
                line -= smallStep;
                text.drawFitted(page, part, textLeft, line + 3, textWidth, address.size(), 4.6f, false, HEADER_SOFT);
            }
        }
        if (school.phone() != null) {
            line -= smallStep;
            text.drawFitted(page, "Ph: " + school.phone(), textLeft, line + 3, textWidth, 5.3f, 4.6f, false, HEADER_SOFT);
        }

        // The session, reading upwards on the strip.
        if (design.showSession() && school.session() != null) {
            float w = text.width(school.session(), 7, true);
            page.saveGraphicsState();
            page.transform(Matrix.getRotateInstance(Math.PI / 2, x + STRIP / 2 + 2.5f, bodyTop - 70 - w / 2));
            text.draw(page, school.session(), 0, 0, 7, true, Color.WHITE);
            page.restoreGraphicsState();
        }

        // The middle: IDENTITY CARD, the photo large and centred, the name under it, then the details.
        // A staff card has five details, the designation and the STAFF strip to fit: the strip says
        // what the card is, so it leaves out the title, and its rows sit a little closer.
        float contentLeft = x + CONTENT_LEFT;
        float contentWidth = right - RIGHT - contentLeft;
        if (!card.staff()) {
            centred(text, page, "IDENTITY CARD", contentLeft, bodyTop - 12, 7.5f, true, design.brand(), contentWidth);
        }
        float rowStep = card.staff() ? STAFF_ROW : ROW;
        // Clear of the signature box and Principal under it.
        float signTop = card.staff() ? 30 : 34;

        PdfText.Lines child = text.layout(card.name(), contentWidth, 9.5f, 6.5f, true);
        List<String[]> rows = rows(design, card, school);
        // A staff card keeps a strip along the bottom: everything else sits above it.
        float bottom = y + (card.staff() ? STAFF_STRIP : 0);
        float photoTop = bodyTop - (card.staff() ? 7 : 17);
        // As large as the space allows, above every detail the design has and clear of the
        // signature: the same for every card of a section, whatever each one has filled in.
        // A name on two lines takes its extra line from the photo.
        int detailCount = card.staff() ? design.staffFields().size() : design.fields().size();
        float room = photoTop - (bottom + signTop) - 10 - 9.5f - 6 - detailCount * rowStep
                - (child.lines().size() - 1) * (child.size() + 2)
                - (card.subtitle() == null ? 0 : SUBTITLE);
        float photoH = Math.max(card.staff() ? 48 : 56, Math.min(92, room));
        float photoW = photoH * PHOTO_RATIO;
        float photoX = contentLeft + (contentWidth - photoW) / 2;
        float photoY = photoTop - photoH;
        PDImageXObject photo = photo(document, card.photo());
        roundedRect(page, photoX, photoY, photoW, photoH, 7);
        page.setNonStrokingColor(Color.WHITE);
        page.fill();
        if (photo == null) {
            centred(text, page, "Photo", photoX, photoY + photoH / 2 - 2, 6.5f, false, MUTED, photoW);
        } else {
            page.saveGraphicsState();
            roundedRect(page, photoX, photoY, photoW, photoH, 7);
            page.clip();
            page.drawImage(photo, photoX, photoY, photoW, photoH);
            page.restoreGraphicsState();
        }
        page.setStrokingColor(design.brand());
        page.setLineWidth(1.3f);
        roundedRect(page, photoX, photoY, photoW, photoH, 7);
        page.stroke();

        float row = photoY - 10;
        for (String part : child.lines()) {
            centred(text, page, part, contentLeft, row, child.size(), true, design.brand(), contentWidth);
            row -= child.size() + 2;
        }
        if (card.subtitle() != null) {
            // The designation, in bold under the name.
            centred(text, page, card.subtitle(), contentLeft, row + 0.5f, 7.5f, true, INK, contentWidth);
            row -= SUBTITLE;
        }
        row -= 6;
        float labelX = x + 32;
        float colonX = x + 82;
        float valueX = colonX + 5;
        float valueWidth = right - RIGHT - valueX;
        for (String[] item : rows) {
            text.draw(page, item[0], labelX, row, 5.8f, true, design.brand());
            text.draw(page, ":", colonX, row, 6, true, design.brand());
            text.drawFitted(page, item[1], valueX, row, valueWidth, 6.8f, 5, false, INK);
            row -= rowStep;
        }

        // The principal: the signature when there is one, else a line to sign on.
        float signRight = right - RIGHT;
        float signLeft = signRight - 54;
        if (signature != null) {
            drawContained(page, signature, signLeft, bottom + 13, 54, signTop - 14);
        } else {
            page.setStrokingColor(MUTED);
            page.setLineWidth(0.5f);
            page.moveTo(signLeft, bottom + 15);
            page.lineTo(signRight, bottom + 15);
            page.stroke();
        }
        float w = text.width("Principal", 6.5f, true);
        text.draw(page, "Principal", signLeft + (54 - w) / 2, bottom + 6, 6.5f, true, design.brand());

        if (card.staff()) {
            // A solid strip in the second curve's colour, STAFF large across it in the brand colour.
            fill(page, design.accent2(), x, y, WIDTH, STAFF_STRIP);
            // With a code, it sits in the bottom left corner on its own white square, standing on
            // the strip; STAFF is centred in the rest of the strip.
            float from = card.qr() == null ? x : x + QR_LEFT + QR_SIZE;
            float staffWidth = text.width("STAFF", 14, true);
            text.draw(page, "STAFF", from + (x + WIDTH - from - staffWidth) / 2, y + 5.5f, 14, true, design.brand());
            if (card.qr() != null) {
                qr(page, card.qr(), x + QR_LEFT, y + QR_BOTTOM, QR_SIZE);
            }
        }

        // Where to cut: marks at the corners (2026-12-06), drawn by the sheet; nothing on the card itself.
    }

    /** The template's details for this kind of card, in its order, leaving out any this one does not have. */
    private static List<String[]> rows(IdCardTemplate design, Card card, School school) {
        List<String[]> rows = new ArrayList<>();
        for (IdCardTemplate.Field field : card.staff() ? design.staffFields() : design.fields()) {
            String value = field == IdCardTemplate.Field.VALID_TILL
                    ? (school.validTill() == null ? null : DAY.format(school.validTill()))
                    : field == IdCardTemplate.Field.ACADEMIC_YEAR ? school.session()
                    : card.details().get(field);
            if (value != null) {
                rows.add(new String[] {field.label, value});
            }
        }
        return rows;
    }

    // =====================================================================
    // Shapes
    // =====================================================================

    /**
     * The left strip: narrow under the band, sweeping wider to the bottom.
     * {@code shift} moves its curved edge right, for the green and yellow lines.
     */
    private static void strip(PDPageContentStream page, float x, float y, float bodyTop, float shift)
            throws IOException {
        page.moveTo(x, bodyTop);
        page.lineTo(x + STRIP + shift, bodyTop);
        curve(page, x, y, bodyTop, shift);
        page.lineTo(x, y);
        page.closePath();
    }

    private static void stripEdge(PDPageContentStream page, float x, float y, float bodyTop, float shift)
            throws IOException {
        page.moveTo(x + STRIP + shift, bodyTop);
        curve(page, x, y, bodyTop, shift);
    }

    private static void curve(PDPageContentStream page, float x, float y, float bodyTop, float shift)
            throws IOException {
        float height = bodyTop - y;
        page.curveTo(x + STRIP + shift, y + height * 0.45f,
                x + STRIP + 4 + shift, y + height * 0.18f,
                x + STRIP + 18 + shift, y);
    }

    static void roundedRect(PDPageContentStream page, float x, float y, float w, float h, float r)
            throws IOException {
        float k = 0.5523f * r;
        page.moveTo(x + r, y);
        page.lineTo(x + w - r, y);
        page.curveTo(x + w - r + k, y, x + w, y + r - k, x + w, y + r);
        page.lineTo(x + w, y + h - r);
        page.curveTo(x + w, y + h - r + k, x + w - r + k, y + h, x + w - r, y + h);
        page.lineTo(x + r, y + h);
        page.curveTo(x + r - k, y + h, x, y + h - r + k, x, y + h - r);
        page.lineTo(x, y + r);
        page.curveTo(x, y + r - k, x + r - k, y, x + r, y);
        page.closePath();
    }

    /**
     * A QR code as squares, so it prints sharp at any size: on a white square
     * with a quiet border two modules wide, as scanners need. Medium error
     * correction: a scratched or bent card still reads.
     */
    static void qr(PDPageContentStream page, String content, float x, float y, float size) throws IOException {
        BitMatrix matrix;
        try {
            matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, Map.of(
                    EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN, 0));
        } catch (WriterException e) {
            throw new IllegalStateException("The card's code does not fit in a QR code", e);
        }
        int modules = matrix.getWidth();
        float cell = size / (modules + 4);
        fill(page, Color.WHITE, x, y, size, size);
        page.setNonStrokingColor(Color.BLACK);
        float left = x + 2 * cell;
        float top = y + size - 2 * cell;
        for (int row = 0; row < modules; row++) {
            int col = 0;
            while (col < modules) {
                if (!matrix.get(col, row)) {
                    col++;
                    continue;
                }
                int start = col;
                while (col < modules && matrix.get(col, row)) {
                    col++;
                }
                // A hair wider and taller, so neighbouring squares leave no white seam.
                page.addRect(left + start * cell, top - (row + 1) * cell, (col - start) * cell + 0.02f, cell + 0.02f);
            }
        }
        page.fill();
    }

    private static void fill(PDPageContentStream page, Color color, float x, float y, float w, float h)
            throws IOException {
        page.setNonStrokingColor(color);
        page.addRect(x, y, w, h);
        page.fill();
    }

    /** A line centred in the box from {@code left}, {@code width} wide; smaller if it does not fit. */
    private static void centred(PdfText text, PDPageContentStream page, String line, float left, float y,
                                float size, boolean bold, Color color, float width) throws IOException {
        float w = Math.min(text.width(line, size, bold), width);
        text.drawFitted(page, line, left + (width - w) / 2, y, width, size, Math.max(5, size - 2), bold, color);
    }

    // =====================================================================
    // Pictures
    // =====================================================================

    /**
     * A logo or signature, transparency and all, no larger than it needs to
     * print; a signature with its paper made see-through.
     */
    static PDImageXObject picture(PDDocument document, byte[] bytes, int longestSide, boolean inkOnly)
            throws IOException {
        BufferedImage image = decode(bytes);
        if (image == null) {
            return null;
        }
        if (inkOnly) {
            image = SignatureInk.cleanAndTrim(image);
        }
        int longest = Math.max(image.getWidth(), image.getHeight());
        if (longest > longestSide) {
            float scale = (float) longestSide / longest;
            image = scaled(image, Math.max(1, Math.round(image.getWidth() * scale)),
                    Math.max(1, Math.round(image.getHeight() * scale)), BufferedImage.TYPE_INT_ARGB);
        }
        return LosslessFactory.createFromImage(document, image);
    }

    /** The photo cut to passport shape from its middle, at print resolution, as a JPEG. */
    static PDImageXObject photo(PDDocument document, byte[] bytes) throws IOException {
        BufferedImage image = decode(bytes);
        if (image == null) {
            return null;
        }
        float want = PHOTO_RATIO;
        int w = image.getWidth();
        int h = image.getHeight();
        int cropW = w;
        int cropH = h;
        if ((float) w / h > want) {
            cropW = Math.max(1, Math.round(h * want));
        } else {
            cropH = Math.max(1, Math.round(w / want));
        }
        BufferedImage cropped = image.getSubimage((w - cropW) / 2, (h - cropH) / 2, cropW, cropH);
        // About 300 dots an inch at the printed size; on white, as a JPEG has no transparency.
        BufferedImage printed = scaled(cropped, 280, 350, BufferedImage.TYPE_INT_RGB);
        return JPEGFactory.createFromImage(document, printed, 0.85f);
    }

    static void drawContained(PDPageContentStream page, PDImageXObject image, float x, float y,
                                      float w, float h) throws IOException {
        float scale = Math.min(w / image.getWidth(), h / image.getHeight());
        float dw = image.getWidth() * scale;
        float dh = image.getHeight() * scale;
        page.drawImage(image, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh);
    }

    static BufferedImage decode(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            return null;
        }
    }

    static BufferedImage scaled(BufferedImage source, int w, int h, int type) {
        BufferedImage out = new BufferedImage(w, h, type);
        Graphics2D g = out.createGraphics();
        try {
            if (type == BufferedImage.TYPE_INT_RGB) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, w, h);
            }
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }
}

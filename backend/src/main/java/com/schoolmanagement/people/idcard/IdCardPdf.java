package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.pdf.PdfText;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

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
import java.util.List;

/**
 * Student ID cards on A4: ten to a page, two across and five down, each the
 * size of a bank card (85.6 x 54 mm). The thin border round each card is
 * where to cut.
 *
 * <p>What a card shows is the owner's decision (2026-10-30): the school's
 * logo, name, address and phone; the child's photo, name, class and section,
 * roll number and blood group; how long it is valid; and a line for the
 * principal to sign. Nothing else -- no date of birth, admission number or
 * parent's details -- since a lost card is read by strangers.
 */
final class IdCardPdf {

    /** What the card needs from the school. */
    record School(String name, String address, String phone, byte[] logo, LocalDate validTill) {
    }

    /** What the card needs from one child. */
    record Card(String name, String classAndSection, String rollNumber, String bloodGroup, byte[] photo) {
    }

    private static final float MM = 72f / 25.4f;
    static final float WIDTH = 85.6f * MM;
    static final float HEIGHT = 53.98f * MM;
    static final int ACROSS = 2;
    static final int DOWN = 5;
    static final int PER_PAGE = ACROSS * DOWN;

    private static final float BAND = 40;
    private static final float PAD = 8;
    private static final float PHOTO_W = 60;
    private static final float PHOTO_H = 75;

    private static final Color BRAND = new Color(30, 64, 175);
    private static final Color INK = new Color(17, 24, 39);
    private static final Color MUTED = new Color(75, 85, 99);
    private static final Color CUT = new Color(190, 195, 205);
    private static final Color PHOTO_EMPTY = new Color(229, 231, 235);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private IdCardPdf() {
    }

    static byte[] write(School school, List<Card> cards) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("Student ID cards - " + school.name());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            // One copy of the logo, however many cards show it.
            PDImageXObject logo = logo(document, school.logo());

            for (int first = 0; first < cards.size(); first += PER_PAGE) {
                PDPage page = new PDPage(PDRectangle.A4);
                document.addPage(page);
                float left = (PDRectangle.A4.getWidth() - ACROSS * WIDTH) / 2;
                float top = PDRectangle.A4.getHeight() - (PDRectangle.A4.getHeight() - DOWN * HEIGHT) / 2;
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    for (int i = first; i < Math.min(first + PER_PAGE, cards.size()); i++) {
                        int slot = i - first;
                        float x = left + (slot % ACROSS) * WIDTH;
                        float y = top - (slot / ACROSS + 1) * HEIGHT;
                        card(document, content, text, school, logo, cards.get(i), x, y);
                    }
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One card with its bottom-left corner at (x, y). */
    private static void card(PDDocument document, PDPageContentStream page, PdfText text, School school,
                             PDImageXObject logo, Card card, float x, float y) throws IOException {
        float right = x + WIDTH;
        float topEdge = y + HEIGHT;
        float textLeft = logo == null ? x + PAD : x + 41;
        float bandWidth = right - PAD + 2 - textLeft;

        // The school's band across the top, a little deeper when the name needs two lines.
        PdfText.Lines schoolName = text.layout(school.name(), bandWidth, 10, 7, true);
        float nameLine = schoolName.size() + 1;
        float band = BAND + (schoolName.lines().size() - 1) * (nameLine - 2);
        page.setNonStrokingColor(BRAND);
        page.addRect(x, topEdge - band, WIDTH, band);
        page.fill();

        if (logo != null) {
            float box = 30;
            float boxX = x + 5;
            float boxY = topEdge - 5 - box;
            page.setNonStrokingColor(Color.WHITE);
            page.addRect(boxX, boxY, box, box);
            page.fill();
            drawContained(page, logo, boxX + 2, boxY + 2, box - 4, box - 4);
        }
        float line = text.draw(page, schoolName, textLeft, topEdge - 15, bandWidth, nameLine, true, Color.WHITE) - 9.5f;
        if (school.address() != null) {
            text.drawFitted(page, school.address(), textLeft, line, bandWidth, 6, 5, false, Color.WHITE);
            line -= 8;
        }
        if (school.phone() != null) {
            text.drawFitted(page, "Phone: " + school.phone(), textLeft, line, bandWidth, 6, 5, false, Color.WHITE);
        }

        // The photo, or an empty grey frame for one to be stuck on.
        float photoX = x + PAD;
        float photoY = y + 22;
        PDImageXObject photo = photo(document, card.photo());
        if (photo == null) {
            page.setNonStrokingColor(PHOTO_EMPTY);
            page.addRect(photoX, photoY, PHOTO_W, PHOTO_H);
            page.fill();
            float w = text.width("Photo", 6.5f, false);
            text.draw(page, "Photo", photoX + (PHOTO_W - w) / 2, photoY + PHOTO_H / 2 - 2, 6.5f, false, MUTED);
        } else {
            page.drawImage(photo, photoX, photoY, PHOTO_W, PHOTO_H);
        }
        page.setStrokingColor(CUT);
        page.setLineWidth(0.5f);
        page.addRect(photoX, photoY, PHOTO_W, PHOTO_H);
        page.stroke();

        // The child.
        float column = photoX + PHOTO_W + 9;
        float columnWidth = right - PAD - column;
        PdfText.Lines name = text.layout(card.name(), columnWidth, 11, 7.5f, true);
        float row = text.draw(page, name, column, photoY + PHOTO_H - 9, columnWidth, name.size() + 1.5f, true, INK) - 16;
        for (String[] item : rows(card)) {
            text.draw(page, item[0], column, row, 6.5f, false, MUTED);
            text.drawFitted(page, item[1], column + 44, row, columnWidth - 44, 8.5f, 6, true, INK);
            row -= 12.5f;
        }

        // Valid till, and the principal's line.
        if (school.validTill() != null) {
            text.draw(page, "Valid till " + DAY.format(school.validTill()), x + PAD, y + 8, 6.5f, false, MUTED);
        }
        float signLeft = right - PAD - 64;
        page.setStrokingColor(MUTED);
        page.setLineWidth(0.5f);
        page.moveTo(signLeft, y + 17);
        page.lineTo(right - PAD, y + 17);
        page.stroke();
        float w = text.width("Principal", 6.5f, false);
        text.draw(page, "Principal", signLeft + (64 - w) / 2, y + 8, 6.5f, false, MUTED);

        // Where to cut.
        page.setStrokingColor(CUT);
        page.setLineWidth(0.4f);
        page.addRect(x, y, WIDTH, HEIGHT);
        page.stroke();
    }

    private static List<String[]> rows(Card card) {
        List<String[]> rows = new ArrayList<>();
        if (card.classAndSection() != null) {
            rows.add(new String[] {"Class", card.classAndSection()});
        }
        if (card.rollNumber() != null) {
            rows.add(new String[] {"Roll no.", card.rollNumber()});
        }
        if (card.bloodGroup() != null) {
            rows.add(new String[] {"Blood group", card.bloodGroup()});
        }
        return rows;
    }

    // =====================================================================
    // Pictures
    // =====================================================================

    /** The logo kept as it is, transparency and all, no larger than it needs to print. */
    private static PDImageXObject logo(PDDocument document, byte[] bytes) throws IOException {
        BufferedImage image = decode(bytes);
        if (image == null) {
            return null;
        }
        int longest = Math.max(image.getWidth(), image.getHeight());
        if (longest > 240) {
            float scale = 240f / longest;
            image = scaled(image, Math.max(1, Math.round(image.getWidth() * scale)),
                    Math.max(1, Math.round(image.getHeight() * scale)), BufferedImage.TYPE_INT_ARGB);
        }
        return LosslessFactory.createFromImage(document, image);
    }

    /** The photo cut to passport shape from its middle, at print resolution, as a JPEG. */
    private static PDImageXObject photo(PDDocument document, byte[] bytes) throws IOException {
        BufferedImage image = decode(bytes);
        if (image == null) {
            return null;
        }
        float want = PHOTO_W / PHOTO_H;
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
        BufferedImage printed = scaled(cropped, 250, 312, BufferedImage.TYPE_INT_RGB);
        return JPEGFactory.createFromImage(document, printed, 0.85f);
    }

    private static void drawContained(PDPageContentStream page, PDImageXObject image, float x, float y,
                                      float w, float h) throws IOException {
        float scale = Math.min(w / image.getWidth(), h / image.getHeight());
        float dw = image.getWidth() * scale;
        float dh = image.getHeight() * scale;
        page.drawImage(image, x + (w - dw) / 2, y + (h - dh) / 2, dw, dh);
    }

    private static BufferedImage decode(byte[] bytes) {
        if (bytes == null) {
            return null;
        }
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException e) {
            return null;
        }
    }

    private static BufferedImage scaled(BufferedImage source, int w, int h, int type) {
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

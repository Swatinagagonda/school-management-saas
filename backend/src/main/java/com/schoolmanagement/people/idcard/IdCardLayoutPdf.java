package com.schoolmanagement.people.idcard;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.oned.Code128Writer;
import com.schoolmanagement.common.pdf.PdfText;
import com.schoolmanagement.people.idcard.CardLayout.Field;
import com.schoolmanagement.people.idcard.CardLayout.Layer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Draws any {@link CardLayout} (owner, 2026-11-30): the designer's cards, front and back.
 *
 * <p>Print sheets are A4 with as many cards as fit and a thin cut line round each. When the design has a back, each
 * sheet of fronts is followed by a sheet of backs laid out mirror-wise, so a two-sided print on the long edge puts
 * every back behind its own front. A single card on a page of its own size is used for previews.
 */
final class IdCardLayoutPdf {

    private static final float MM = 72f / 25.4f;
    private static final float SHEET_MARGIN = 8 * MM;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    enum Side { FRONT, BACK }

    private IdCardLayoutPdf() {
    }

    /** How many cards fit across and down an A4 sheet, with the gap between them. */
    static int[] grid(CardLayout layout) {
        float w = (float) layout.widthMm() * MM;
        float h = (float) layout.heightMm() * MM;
        float gap = IdCardPdf.GAP;
        int across = Math.max(1, (int) ((PDRectangle.A4.getWidth() - 2 * SHEET_MARGIN + gap) / (w + gap)));
        int down = Math.max(1, (int) ((PDRectangle.A4.getHeight() - 2 * SHEET_MARGIN + gap) / (h + gap)));
        return new int[] {across, down};
    }

    /** Where the first card sits on a sheet, in points from the top-left: left, top, width, height. */
    static float[] firstSlot(CardLayout layout) {
        int[] grid = grid(layout);
        float w = (float) layout.widthMm() * MM;
        float h = (float) layout.heightMm() * MM;
        return new float[] {IdCardPdf.sheetLeft(grid[0], w), IdCardPdf.sheetTop(grid[1], h), w, h};
    }

    /** Every card on A4 sheets, ready to print and cut. */
    static byte[] sheets(CardLayout layout, IdCardPdf.School school, List<IdCardPdf.Card> cards, String title) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle(title + " - " + school.name());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            Shared shared = new Shared(document, school, com.schoolmanagement.common.pdf.PdfFonts.Family.valueOf(layout.font()));
            int[] grid = grid(layout);
            int perPage = grid[0] * grid[1];
            float w = (float) layout.widthMm() * MM;
            float h = (float) layout.heightMm() * MM;
            float left = IdCardPdf.sheetLeft(grid[0], w);
            float top = PDRectangle.A4.getHeight() - IdCardPdf.sheetTop(grid[1], h);
            float gap = IdCardPdf.GAP;
            for (int first = 0; first < cards.size(); first += perPage) {
                int last = Math.min(first + perPage, cards.size());
                for (Side side : layout.back() == null ? List.of(Side.FRONT) : List.of(Side.FRONT, Side.BACK)) {
                    PDPage page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                        for (int i = first; i < last; i++) {
                            int slot = i - first;
                            int column = slot % grid[0];
                            // Backs mirror left to right, so each lands behind its front.
                            if (side == Side.BACK) {
                                column = grid[0] - 1 - column;
                            }
                            float x = left + column * (w + gap);
                            float y = top - (slot / grid[0]) * (h + gap) - h;
                            card(content, shared, layout, side, cards.get(i), x, y);
                            IdCardPdf.cutMarks(content, x, y, w, h);
                        }
                    }
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Every card for a PVC card printer (owner, 2026-12-11): one card to a page exactly the card's size, its back on
     * the next page when it has one.
     */
    static byte[] pvc(CardLayout layout, IdCardPdf.School school, List<IdCardPdf.Card> cards, String title) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle(title + " - " + school.name());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            Shared shared = new Shared(document, school, com.schoolmanagement.common.pdf.PdfFonts.Family.valueOf(layout.font()));
            PDRectangle size = new PDRectangle((float) layout.widthMm() * MM, (float) layout.heightMm() * MM);
            for (IdCardPdf.Card card : cards) {
                for (Side side : layout.back() == null ? List.of(Side.FRONT) : List.of(Side.FRONT, Side.BACK)) {
                    PDPage page = new PDPage(size);
                    document.addPage(page);
                    try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                        card(content, shared, layout, side, card, 0, 0);
                    }
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** One side of one card, on a page exactly the card's size: for the designer's preview and "Try print". */
    static byte[] single(CardLayout layout, IdCardPdf.School school, IdCardPdf.Card card, Side side) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Shared shared = new Shared(document, school, com.schoolmanagement.common.pdf.PdfFonts.Family.valueOf(layout.font()));
            PDPage page = new PDPage(new PDRectangle((float) layout.widthMm() * MM, (float) layout.heightMm() * MM));
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                card(content, shared, layout, side, card, 0, 0);
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // =====================================================================

    /** What every card on a document shares: the fonts, the logo and the signature, loaded once. */
    private static final class Shared {
        final PDDocument document;
        final PdfText text;
        final IdCardPdf.School school;
        final PDImageXObject logo;
        final PDImageXObject signature;
        /** The school's own card picture, cropped to fill a box of one shape; made on first use. */
        PDImageXObject picture;
        float pictureShape;
        /** The same for the back picture (2026-12-06). */
        PDImageXObject backPicture;
        float backPictureShape;

        /** The card's own font, and any other a text asks for (the free designer, 2026-12-11), loaded once each. */
        final com.schoolmanagement.common.pdf.PdfFonts.Family family;
        private final java.util.Map<String, PdfText> others = new java.util.HashMap<>();

        PdfText textFor(String font) throws IOException {
            if (font == null || font.isBlank() || font.equals(family.name())) {
                return text;
            }
            PdfText other = others.get(font);
            if (other == null) {
                other = new PdfText(document, com.schoolmanagement.common.pdf.PdfFonts.Family.valueOf(font));
                others.put(font, other);
            }
            return other;
        }

        Shared(PDDocument document, IdCardPdf.School school) throws IOException {
            this(document, school, com.schoolmanagement.common.pdf.PdfFonts.Family.NOTO_SANS);
        }

        Shared(PDDocument document, IdCardPdf.School school, com.schoolmanagement.common.pdf.PdfFonts.Family family)
                throws IOException {
            this.document = document;
            this.text = new PdfText(document, family);
            this.family = family;
            this.school = school;
            this.logo = IdCardPdf.picture(document, school.logo(), 300, false);
            this.signature = IdCardPdf.picture(document, school.signature(), 300, true);
        }
    }

    private static void card(PDPageContentStream page, Shared shared, CardLayout layout, Side side,
                             IdCardPdf.Card card, float x0, float y0) throws IOException {
        float w = (float) layout.widthMm() * MM;
        float h = (float) layout.heightMm() * MM;
        float corner = (float) layout.cornerMm() * MM;
        page.saveGraphicsState();
        // Nothing is drawn outside the card's own rounded shape.
        IdCardPdf.roundedRect(page, x0, y0, w, h, Math.min(corner, Math.min(w, h) / 2));
        page.clip();
        page.setNonStrokingColor(colour(layout.background(), Color.WHITE));
        page.addRect(x0, y0, w, h);
        page.fill();
        List<Layer> layers = side == Side.BACK && layout.back() != null ? layout.back() : layout.front();
        Map<Field, String> values = values(shared.school, card);
        for (Layer layer : layers) {
            if (!layer.hidden()) {
                draw(page, shared, layer, card, values, x0, y0 + h);
            }
        }
        page.restoreGraphicsState();
    }

    private static void draw(PDPageContentStream page, Shared shared, Layer layer, IdCardPdf.Card card,
                             Map<Field, String> values, float x0, float top) throws IOException {
        float x = x0 + (float) layer.x() * MM;
        float w = (float) layer.w() * MM;
        float h = (float) layer.h() * MM;
        float y = top - (float) layer.y() * MM - h;
        // Turned about its centre (the free designer, 2026-12-11): clockwise on the card is negative in PDF space.
        boolean turned = Math.abs(layer.rotation()) > 0.01;
        if (turned) {
            page.saveGraphicsState();
            float cx = x + w / 2;
            float cy = y + h / 2;
            page.transform(org.apache.pdfbox.util.Matrix.getTranslateInstance(cx, cy));
            page.transform(org.apache.pdfbox.util.Matrix.getRotateInstance(-Math.toRadians(layer.rotation()), 0, 0));
            page.transform(org.apache.pdfbox.util.Matrix.getTranslateInstance(-cx, -cy));
        }
        drawAt(page, shared, layer, card, values, x, y, w, h);
        if (turned) {
            page.restoreGraphicsState();
        }
    }

    private static void drawAt(PDPageContentStream page, Shared shared, Layer layer, IdCardPdf.Card card,
                               Map<Field, String> values, float x, float y, float w, float h) throws IOException {
        switch (layer.type()) {
            case ICON -> icon(page, layer, x, y, w, h);
            case RECT -> shape(page, layer, x, y, w, h, false);
            case CIRCLE -> shape(page, layer, x, y, w, h, true);
            case LINE -> {
                page.setStrokingColor(colour(layer.stroke(), Color.BLACK));
                page.setLineWidth((float) Math.max(0.1, layer.strokeWidth()) * MM);
                page.moveTo(x, y + h);
                page.lineTo(x + w, y);
                page.stroke();
            }
            // A label names its detail in "field": with no value to label, the label is left off too.
            case TEXT -> {
                if (layer.field() == null || values.containsKey(layer.field())) {
                    text(page, shared, layer, layer.text(), x, y, w, h);
                }
            }
            case FIELD -> {
                String value = layer.field() == null ? null : values.get(layer.field());
                if (value != null && !value.isBlank()) {
                    text(page, shared, layer, value, x, y, w, h);
                }
            }
            case PHOTO -> photo(page, shared, layer, card.photo(), x, y, w, h);
            case LOGO -> {
                if (shared.logo != null) {
                    IdCardPdf.drawContained(page, shared.logo, x, y, w, h);
                }
            }
            case SIGNATURE -> {
                if (shared.signature != null) {
                    IdCardPdf.drawContained(page, shared.signature, x, y, w, h);
                }
            }
            // A staff card's own link to the verify page. Student cards carry none (attendance stays manual).
            case QR -> {
                if (card.qr() != null) {
                    float side = Math.min(w, h);
                    IdCardPdf.qr(page, card.qr(), x + (w - side) / 2, y + (h - side) / 2, side);
                }
            }
            case PICTURE -> picture(page, shared, x, y, w, h, false);
            case BACK_PICTURE -> picture(page, shared, x, y, w, h, true);
            case BARCODE -> {
                String code = card.staff() ? card.details().get(IdCardTemplate.Field.EMPLOYEE_ID) : null;
                if (code != null && !code.isBlank()) {
                    barcode(page, code, x, y, w, h);
                }
            }
        }
    }

    /**
     * A small icon (the free designer, 2026-12-11), drawn as a shape in the layer's fill colour so it prints sharp
     * at any size: a phone, a map pin, a blood drop, an envelope, a globe or a star.
     */
    private static void icon(PDPageContentStream page, Layer layer, float x, float y, float w, float h) throws IOException {
        Color ink = colour(layer.fill() != null ? layer.fill() : layer.color(), Color.BLACK);
        float s = Math.min(w, h);
        float ox = x + (w - s) / 2;
        float oy = y + (h - s) / 2;
        page.setNonStrokingColor(ink);
        page.setStrokingColor(ink);
        page.setLineWidth(Math.max(0.4f, s * 0.08f));
        switch (layer.icon() == null ? "STAR" : layer.icon()) {
            case "PIN" -> {
                float r = s * 0.3f;
                float cx = ox + s / 2;
                float cy = oy + s * 0.65f;
                page.moveTo(cx, oy + s * 0.05f);
                page.lineTo(cx - r * 0.95f, cy - r * 0.35f);
                page.lineTo(cx + r * 0.95f, cy - r * 0.35f);
                page.closePath();
                page.fill();
                ellipse(page, cx - r, cy - r, 2 * r, 2 * r);
                page.fill();
                page.setNonStrokingColor(Color.WHITE);
                ellipse(page, cx - r * 0.4f, cy - r * 0.4f, r * 0.8f, r * 0.8f);
                page.fill();
            }
            case "DROP" -> {
                float cx = ox + s / 2;
                float r = s * 0.28f;
                float cy = oy + s * 0.35f;
                page.moveTo(cx, oy + s * 0.95f);
                page.lineTo(cx - r * 0.97f, cy + r * 0.25f);
                page.lineTo(cx + r * 0.97f, cy + r * 0.25f);
                page.closePath();
                page.fill();
                ellipse(page, cx - r, cy - r, 2 * r, 2 * r);
                page.fill();
            }
            case "PHONE" -> {
                IdCardPdf.roundedRect(page, ox + s * 0.28f, oy + s * 0.05f, s * 0.44f, s * 0.9f, s * 0.08f);
                page.fill();
                page.setNonStrokingColor(Color.WHITE);
                page.addRect(ox + s * 0.34f, oy + s * 0.2f, s * 0.32f, s * 0.6f);
                page.fill();
            }
            case "MAIL" -> {
                page.addRect(ox + s * 0.08f, oy + s * 0.22f, s * 0.84f, s * 0.56f);
                page.stroke();
                page.moveTo(ox + s * 0.08f, oy + s * 0.78f);
                page.lineTo(ox + s / 2, oy + s * 0.45f);
                page.lineTo(ox + s * 0.92f, oy + s * 0.78f);
                page.stroke();
            }
            case "GLOBE" -> {
                ellipse(page, ox + s * 0.1f, oy + s * 0.1f, s * 0.8f, s * 0.8f);
                page.stroke();
                ellipse(page, ox + s * 0.32f, oy + s * 0.1f, s * 0.36f, s * 0.8f);
                page.stroke();
                page.moveTo(ox + s * 0.1f, oy + s / 2);
                page.lineTo(ox + s * 0.9f, oy + s / 2);
                page.stroke();
            }
            default -> {
                float cx = ox + s / 2;
                float cy = oy + s / 2;
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI / 2 + i * Math.PI / 5;
                    float r = i % 2 == 0 ? s * 0.48f : s * 0.2f;
                    float px = cx + (float) (r * Math.cos(a));
                    float py = cy + (float) (r * Math.sin(a));
                    if (i == 0) {
                        page.moveTo(px, py);
                    } else {
                        page.lineTo(px, py);
                    }
                }
                page.closePath();
                page.fill();
            }
        }
    }

    private static void shape(PDPageContentStream page, Layer layer, float x, float y, float w, float h, boolean round)
            throws IOException {
        Color fill = colour(layer.fill(), null);
        Color stroke = colour(layer.stroke(), null);
        if (fill == null && stroke == null) {
            return;
        }
        if (round) {
            ellipse(page, x, y, w, h);
        } else {
            IdCardPdf.roundedRect(page, x, y, w, h, Math.min((float) layer.radius() * MM, Math.min(w, h) / 2));
        }
        if (fill != null) {
            page.setNonStrokingColor(fill);
        }
        if (stroke != null) {
            page.setStrokingColor(stroke);
            page.setLineWidth((float) Math.max(0.1, layer.strokeWidth()) * MM);
        }
        if (fill != null && stroke != null) {
            page.fillAndStroke();
        } else if (fill != null) {
            page.fill();
        } else {
            page.stroke();
        }
    }

    private static void ellipse(PDPageContentStream page, float x, float y, float w, float h) throws IOException {
        float k = 0.5523f;
        float rx = w / 2;
        float ry = h / 2;
        float cx = x + rx;
        float cy = y + ry;
        page.moveTo(cx + rx, cy);
        page.curveTo(cx + rx, cy + k * ry, cx + k * rx, cy + ry, cx, cy + ry);
        page.curveTo(cx - k * rx, cy + ry, cx - rx, cy + k * ry, cx - rx, cy);
        page.curveTo(cx - rx, cy - k * ry, cx - k * rx, cy - ry, cx, cy - ry);
        page.curveTo(cx + k * rx, cy - ry, cx + rx, cy - k * ry, cx + rx, cy);
        page.closePath();
    }

    /** Words in a box: as many lines as fit, smaller if need be, aligned as the layer says. */
    private static void text(PDPageContentStream page, Shared shared, Layer layer, String value,
                             float x, float y, float w, float h) throws IOException {
        if (value == null || value.isBlank()) {
            return;
        }
        float size = (float) (layer.size() > 0 ? layer.size() : 8);
        float lineHeight = size * 1.2f;
        int maxLines = Math.max(1, (int) (h / lineHeight));
        PdfText writer = shared.textFor(layer.font());
        PdfText.Lines lines = writer.layout(value.strip(), w, size, Math.max(4, size * 0.6f), layer.bold(), maxLines);
        Color colour = colour(layer.color(), Color.BLACK);
        float used = lines.lines().size() * lines.size() * 1.2f;
        float baseline = y + h - (h - used) / 2 - lines.size();
        for (String line : lines.lines()) {
            float width = Math.min(w, writer.width(line, lines.size(), layer.bold()));
            float at = switch (layer.align() == null ? "LEFT" : layer.align()) {
                case "CENTER" -> x + (w - width) / 2;
                case "RIGHT" -> x + w - width;
                default -> x;
            };
            if (layer.italic()) {
                // No italic in the card fonts: the line leans about 12 degrees about its own baseline.
                page.saveGraphicsState();
                page.transform(new org.apache.pdfbox.util.Matrix(1, 0, 0.21f, 1, -0.21f * baseline, 0));
            }
            writer.drawFitted(page, line, at, baseline, w, lines.size(), lines.size(), layer.bold(), colour);
            if (layer.italic()) {
                page.restoreGraphicsState();
            }
            if (layer.underline()) {
                page.setStrokingColor(colour);
                page.setLineWidth(Math.max(0.3f, lines.size() * 0.06f));
                float under = baseline - lines.size() * 0.14f;
                page.moveTo(at, under);
                page.lineTo(at + width, under);
                page.stroke();
            }
            baseline -= lines.size() * 1.2f;
        }
    }

    /** The person's photo, filling its frame (cropped to fit), round or square; a soft grey when there is none. */
    /** The school's own card picture, filling the box from its centre (like a photo), sharp at 300 dpi. */
    private static void picture(PDPageContentStream page, Shared shared, float x, float y, float w, float h,
                                boolean back) throws IOException {
        PDImageXObject made = back ? shared.backPicture : shared.picture;
        float shape = back ? shared.backPictureShape : shared.pictureShape;
        if (made == null || shape != w / h) {
            BufferedImage image = IdCardPdf.decode(back ? shared.school.backPicture() : shared.school.picture());
            if (image == null) {
                return;
            }
            float want = w / h;
            int iw = image.getWidth();
            int ih = image.getHeight();
            int cw = iw;
            int ch = ih;
            if ((float) iw / ih > want) {
                cw = Math.max(1, Math.round(ih * want));
            } else {
                ch = Math.max(1, Math.round(iw / want));
            }
            BufferedImage cropped = image.getSubimage((iw - cw) / 2, (ih - ch) / 2, cw, ch);
            int pw = Math.max(1, Math.round(w / MM / 25.4f * 300));
            int ph = Math.max(1, Math.round(h / MM / 25.4f * 300));
            made = JPEGFactory.createFromImage(shared.document,
                    IdCardPdf.scaled(cropped, pw, ph, BufferedImage.TYPE_INT_RGB), 0.9f);
            if (back) {
                shared.backPicture = made;
                shared.backPictureShape = want;
            } else {
                shared.picture = made;
                shared.pictureShape = want;
            }
        }
        page.drawImage(made, x, y, w, h);
    }

    private static void photo(PDPageContentStream page, Shared shared, Layer layer, byte[] bytes,
                              float x, float y, float w, float h) throws IOException {
        boolean round = "CIRCLE".equals(layer.shape());
        float radius = Math.min((float) layer.radius() * MM, Math.min(w, h) / 2);
        page.saveGraphicsState();
        if (round) {
            ellipse(page, x, y, w, h);
        } else {
            IdCardPdf.roundedRect(page, x, y, w, h, radius);
        }
        page.clip();
        BufferedImage image = IdCardPdf.decode(bytes);
        if (image == null) {
            page.setNonStrokingColor(new Color(226, 232, 240));
            page.addRect(x, y, w, h);
            page.fill();
            // No photo yet (2026-12-06): say so, as Classic does, so a gap is not mistaken for a printing fault.
            float size = Math.max(4, Math.min(7, w / 5));
            float width = shared.text.width("Photo", size, false);
            shared.text.drawFitted(page, "Photo", x + (w - Math.min(w, width)) / 2, y + h / 2 - size / 3, w, size, size,
                    false, new Color(100, 116, 139));
        } else {
            float want = w / h;
            int iw = image.getWidth();
            int ih = image.getHeight();
            int cw = iw;
            int ch = ih;
            if ((float) iw / ih > want) {
                cw = Math.max(1, Math.round(ih * want));
            } else {
                ch = Math.max(1, Math.round(iw / want));
            }
            BufferedImage cropped = image.getSubimage((iw - cw) / 2, (ih - ch) / 2, cw, ch);
            int pw = Math.max(1, Math.round(w / MM / 25.4f * 300));
            int ph = Math.max(1, Math.round(h / MM / 25.4f * 300));
            PDImageXObject printed = JPEGFactory.createFromImage(shared.document,
                    IdCardPdf.scaled(cropped, pw, ph, BufferedImage.TYPE_INT_RGB), 0.85f);
            page.drawImage(printed, x, y, w, h);
        }
        page.restoreGraphicsState();
        Color stroke = colour(layer.stroke(), null);
        if (stroke != null && layer.strokeWidth() > 0) {
            if (round) {
                ellipse(page, x, y, w, h);
            } else {
                IdCardPdf.roundedRect(page, x, y, w, h, radius);
            }
            page.setStrokingColor(stroke);
            page.setLineWidth((float) layer.strokeWidth() * MM);
            page.stroke();
        }
    }

    /** A Code 128 barcode as bars, sharp at any size, on white. */
    private static void barcode(PDPageContentStream page, String code, float x, float y, float w, float h)
            throws IOException {
        BitMatrix matrix;
        try {
            matrix = new Code128Writer().encode(code, BarcodeFormat.CODE_128, 0, 0);
        } catch (IllegalArgumentException e) {
            return;
        }
        page.setNonStrokingColor(Color.WHITE);
        page.addRect(x, y, w, h);
        page.fill();
        int modules = matrix.getWidth();
        float bar = w / modules;
        page.setNonStrokingColor(Color.BLACK);
        int col = 0;
        while (col < modules) {
            if (!matrix.get(col, 0)) {
                col++;
                continue;
            }
            int start = col;
            while (col < modules && matrix.get(col, 0)) {
                col++;
            }
            page.addRect(x + start * bar, y, (col - start) * bar + 0.01f, h);
        }
        page.fill();
    }

    /** The details, as each FIELD layer prints them. */
    /** A child's further details (2026-12-06), printed only when the school chose them. */
    private static final List<Field> STUDENT_MORE = List.of(Field.DATE_OF_BIRTH, Field.ADMISSION_NUMBER, Field.GENDER,
            Field.STUDENT_PHONE, Field.FATHER_NAME, Field.MOTHER_NAME, Field.PARENT_PHONE, Field.EMERGENCY_CONTACT,
            Field.HOME_ADDRESS);

    /** A member of staff's further details (2026-12-06), printed only when the school chose them. */
    private static final List<Field> STAFF_MORE = List.of(Field.DATE_OF_BIRTH, Field.STAFF_PHONE, Field.EMAIL,
            Field.QUALIFICATION, Field.STAFF_TYPE, Field.HOME_ADDRESS);

    static Map<Field, String> values(IdCardPdf.School school, IdCardPdf.Card card) {
        Map<Field, String> values = new EnumMap<>(Field.class);
        put(values, Field.SCHOOL_NAME, school.name());
        put(values, Field.SCHOOL_ADDRESS, school.address());
        put(values, Field.SCHOOL_PHONE, school.phone());
        put(values, Field.SESSION, school.session());
        put(values, Field.VALID_TILL, school.validTill() == null ? null : DAY.format(school.validTill()));
        put(values, Field.NAME, card.name());
        Map<IdCardTemplate.Field, String> details = card.details();
        if (card.staff()) {
            put(values, Field.DESIGNATION, card.subtitle());
            put(values, Field.EMPLOYEE_ID, details.get(IdCardTemplate.Field.EMPLOYEE_ID));
            put(values, Field.DEPARTMENT, details.get(IdCardTemplate.Field.DEPARTMENT));
            put(values, Field.JOINING_DATE, details.get(IdCardTemplate.Field.JOINING_DATE));
            for (Field more : STAFF_MORE) {
                put(values, more, details.get(IdCardTemplate.Field.valueOf(more.name())));
            }
        } else {
            put(values, Field.CLASS_SECTION, details.get(IdCardTemplate.Field.CLASS_SECTION));
            put(values, Field.ROLL_NUMBER, details.get(IdCardTemplate.Field.ROLL_NUMBER));
            for (Field more : STUDENT_MORE) {
                put(values, more, details.get(IdCardTemplate.Field.valueOf(more.name())));
            }
        }
        put(values, Field.ACADEMIC_YEAR, school.session());
        put(values, Field.BLOOD_GROUP, details.get(IdCardTemplate.Field.BLOOD_GROUP));
        return values;
    }

    private static void put(Map<Field, String> values, Field field, String value) {
        if (value != null && !value.isBlank()) {
            values.put(field, value.strip());
        }
    }

    static Color colour(String hex, Color fallback) {
        if (hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) {
            return fallback;
        }
        return new Color(Integer.parseInt(hex.substring(1), 16));
    }
}

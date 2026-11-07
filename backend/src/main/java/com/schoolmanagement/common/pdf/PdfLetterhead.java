package com.schoolmanagement.common.pdf;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ColorConvertOp;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/**
 * The formal top, background and foot of every PDF the server makes (owner, 2026-11-06), the same as the
 * printouts in the browser: the school's logo, name, address, contact lines and its affiliation and UDISE
 * numbers when set; a faint watermark (the logo in grey, or the school's name when there is no logo) light
 * enough to read text over and to print in black and white; and "Printed on … by …".
 */
public final class PdfLetterhead {

    /**
     * The school as its printouts show it.
     *
     * @param numbers "Affiliation No. … · UDISE …", or null when neither is set
     * @param logo    the logo's bytes, or null
     * @param printed "Printed on 06-11-2026, 3:10 pm by Meena Rao"
     */
    public record Head(String name, String address, String contact, String numbers, byte[] logo,
                       boolean watermark, String printed) {
    }

    /** The logo, read once per document: in colour for the header, in grey for the watermark. */
    public record Images(PDImageXObject logo, PDImageXObject greyLogo) {
    }

    public static final Color INK = new Color(17, 24, 39);
    public static final Color MUTED = new Color(75, 85, 99);
    public static final Color RULE = new Color(209, 213, 219);
    /** Dark enough to print as a clear line in black and white. */
    public static final Color ACCENT = new Color(55, 65, 81);

    /** How strong the watermark is: faint on screen, still visible on a black-and-white printer. */
    private static final float WATERMARK_ALPHA = 0.12f;

    private PdfLetterhead() {
    }

    public static Images images(PDDocument document, Head head) throws IOException {
        if (head.logo() == null) {
            return new Images(null, null);
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(head.logo()));
        } catch (IOException e) {
            return new Images(null, null);
        }
        if (image == null) {
            return new Images(null, null);
        }
        BufferedImage grey = new ColorConvertOp(ColorSpace.getInstance(ColorSpace.CS_GRAY), null).filter(image, null);
        return new Images(LosslessFactory.createFromImage(document, image), LosslessFactory.createFromImage(document, grey));
    }

    /**
     * Draws the letterhead from {@code top} between {@code left} and {@code right}.
     *
     * @return the y just below its rule, where the page's own content starts
     */
    public static float draw(PdfText text, PDPageContentStream content, Head head, Images images,
                             float left, float right, float top) throws IOException {
        float headerLeft = left;
        float box = 56;
        if (images.logo() != null) {
            PDImageXObject logo = images.logo();
            // A wide logo gets a wider space, up to WIDE_LOGO times its height,
            // so a banner logo is not shrunk to a thin strip (owner, 2026-11-07).
            float boxWidth = wideLogoWidth(box, logo.getWidth(), logo.getHeight());
            float scale = Math.min(boxWidth / logo.getWidth(), box / logo.getHeight());
            content.drawImage(logo, left, top - box + (box - logo.getHeight() * scale) / 2,
                    logo.getWidth() * scale, logo.getHeight() * scale);
            headerLeft = left + logo.getWidth() * scale + 14;
        }
        float width = right - headerLeft;
        PdfText.Lines name = text.layout(head.name(), width, 18, 12, true);
        float y = text.draw(content, name, headerLeft, top - 18, width, name.size() + 3, true, INK);
        for (String line : new String[] {head.address(), head.contact(), head.numbers()}) {
            if (line != null && !line.isBlank()) {
                y -= 13;
                text.drawFitted(content, line, headerLeft, y, width, 9.5f, 7.5f, false, MUTED);
            }
        }
        y = Math.min(y, top - box) - 12;
        content.setStrokingColor(ACCENT);
        content.setLineWidth(1.2f);
        content.moveTo(left, y);
        content.lineTo(right, y);
        content.stroke();
        return y;
    }

    /** How wide a logo's space may be, at most this many times its height. */
    public static final float WIDE_LOGO = 2.5f;

    /**
     * The width of a logo's space for a given height: square for a square or
     * tall logo, wider for a wide one, up to {@link #WIDE_LOGO} times the height.
     */
    public static float wideLogoWidth(float height, int imageWidth, int imageHeight) {
        if (imageWidth <= 0 || imageHeight <= 0) {
            return height;
        }
        float ratio = imageWidth / (float) imageHeight;
        return height * Math.max(1, Math.min(WIDE_LOGO, ratio));
    }

    /** The faint watermark in the middle of the page; draw it first, so everything else sits on top. */
    public static void watermark(PdfText text, PDPageContentStream content, Head head, Images images,
                                 PDRectangle page) throws IOException {
        if (!head.watermark()) {
            return;
        }
        content.saveGraphicsState();
        PDExtendedGraphicsState faint = new PDExtendedGraphicsState();
        faint.setNonStrokingAlphaConstant(WATERMARK_ALPHA);
        faint.setStrokingAlphaConstant(WATERMARK_ALPHA);
        content.setGraphicsStateParameters(faint);
        if (images.greyLogo() != null) {
            PDImageXObject logo = images.greyLogo();
            float size = Math.min(page.getWidth(), page.getHeight()) * 0.55f;
            float scale = Math.min(size / logo.getWidth(), size / logo.getHeight());
            float w = logo.getWidth() * scale;
            float h = logo.getHeight() * scale;
            content.drawImage(logo, (page.getWidth() - w) / 2, (page.getHeight() - h) / 2, w, h);
        } else {
            float size = 54;
            float w = text.width(head.name(), size, true);
            float maxWidth = page.getWidth() * 0.9f;
            if (w > maxWidth) {
                size = size * maxWidth / w;
                w = maxWidth;
            }
            content.transform(Matrix.getRotateInstance(Math.toRadians(35), page.getWidth() / 2, page.getHeight() / 2));
            text.draw(content, head.name(), -w / 2, -size / 3, size, true, Color.BLACK);
        }
        content.restoreGraphicsState();
    }

    /** "Printed on … by …" at the page's foot, with "Page n of m" at the right when there is more than one. */
    public static void footer(PdfText text, PDPageContentStream content, Head head, float left, float right,
                              float y, int page, int pages) throws IOException {
        content.setStrokingColor(RULE);
        content.setLineWidth(0.5f);
        content.moveTo(left, y + 11);
        content.lineTo(right, y + 11);
        content.stroke();
        if (head.printed() != null) {
            text.drawFitted(content, head.printed(), left, y, (right - left) * 0.7f, 8, 6.5f, false, MUTED);
        }
        if (pages > 1) {
            String label = "Page %d of %d".formatted(page, pages);
            text.draw(content, label, right - text.width(label, 8, false), y, 8, false, MUTED);
        }
    }
}

package com.schoolmanagement.people.idcard;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * A picture of the cards, for the preview before downloading or printing:
 * drawn from the very PDF that would print, so the two cannot differ. A
 * picture rather than the PDF itself because a phone's browser cannot show a
 * PDF inside a page.
 */
final class IdCardPreview {

    /** Sharp on a laptop screen, small enough to send quickly. */
    private static final float DPI = 160;

    /** @param pages how many A4 pages the PDF has */
    record Picture(byte[] png, int pages) {
    }

    private IdCardPreview() {
    }

    /** One child's card on its own. */
    static Picture ofCard(byte[] pdf) {
        return render(pdf, true);
    }

    /** The first page of a section's cards. */
    static Picture ofFirstPage(byte[] pdf) {
        return render(pdf, false);
    }

    /** One area of the first page, in points from its top-left corner: a designed card's first slot. */
    static Picture ofArea(byte[] pdf, float left, float top, float width, float height) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, DPI, ImageType.RGB);
            float scale = DPI / 72f;
            int x = Math.round(left * scale);
            int y = Math.round(top * scale);
            page = page.getSubimage(x, y, Math.min(Math.round(width * scale) + 1, page.getWidth() - x),
                    Math.min(Math.round(height * scale) + 1, page.getHeight() - y));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(page, "png", out);
            return new Picture(out.toByteArray(), document.getNumberOfPages());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Picture render(byte[] pdf, boolean cardOnly) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            BufferedImage page = new PDFRenderer(document).renderImageWithDPI(0, DPI, ImageType.RGB);
            if (cardOnly) {
                float scale = DPI / 72f;
                int left = Math.round(IdCardPdf.sheetLeft(IdCardPdf.ACROSS, IdCardPdf.WIDTH) * scale);
                int top = Math.round(IdCardPdf.sheetTop(IdCardPdf.DOWN, IdCardPdf.HEIGHT) * scale);
                page = page.getSubimage(left, top,
                        Math.min(Math.round(IdCardPdf.WIDTH * scale) + 1, page.getWidth() - left),
                        Math.min(Math.round(IdCardPdf.HEIGHT * scale) + 1, page.getHeight() - top));
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(page, "png", out);
            return new Picture(out.toByteArray(), document.getNumberOfPages());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

package com.schoolmanagement.common.storage;

import com.schoolmanagement.common.error.BusinessRuleException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Iterator;

/**
 * Re-saves an uploaded picture so that only the picture is kept (Phase 16
 * review, finding 4).
 *
 * <p>A phone photo carries metadata: the GPS position where it was taken, the
 * device, the time. Stored byte for byte, a child's photo taken at home would
 * tell everyone allowed to see it where the child lives. Decoding the pixels
 * and writing a fresh file leaves all of that behind.
 *
 * <p>On the way:
 * <ul>
 *   <li>the size in pixels is checked from the header <em>before</em> decoding,
 *       so a small file claiming enormous dimensions is refused rather than
 *       filling memory -- here or in the browser of whoever views it;</li>
 *   <li>the picture is turned upright. Phones save a photo as the sensor saw
 *       it with an "orientation" tag saying how to turn it; re-saving drops the
 *       tag, so the turn is made here;</li>
 *   <li>it is scaled down to what a card, a slip or a letterhead needs.</li>
 * </ul>
 * A photo becomes a JPEG; a logo becomes a PNG, which keeps transparency.
 */
public final class ImagePreparer {

    /** Refused before decoding: about a 7,000 by 6,000 photo, far beyond any phone camera's need here. */
    static final long MAX_PIXELS = 40_000_000L;

    /** What the picture is for. */
    public enum Use {
        /** A student's or staff member's photo: JPEG, longest side at most 1200 px. */
        PHOTO(1200, ImageType.JPEG),
        /** The school's logo: PNG, longest side at most 1000 px. */
        LOGO(1000, ImageType.PNG),
        /** The principal's signature: PNG, so a transparent background stays transparent. */
        SIGNATURE(800, ImageType.PNG),
        /** A school's own ID card picture (2026-12-03): PNG, so its colours stay exact; longest side 1400 px. */
        CARD_PICTURE(1400, ImageType.PNG);

        private final int maxSide;
        private final ImageType output;

        Use(int maxSide, ImageType output) {
            this.maxSide = maxSide;
            this.output = output;
        }
    }

    /** The cleaned picture, ready to store. */
    public record Prepared(byte[] content, ImageType type) {
    }

    private ImagePreparer() {
    }

    /**
     * Checks an upload (size, real type -- see {@link ImageUpload}) and
     * re-saves it for its use.
     *
     * @param what how messages name it: "photo", "logo"
     */
    public static Prepared prepare(byte[] content, Use use, String what) {
        ImageType type = ImageUpload.check(content, what);
        BufferedImage image = decode(content, what);
        image = scaleDown(image, use.maxSide);
        if (type == ImageType.JPEG) {
            image = upright(image, JpegOrientation.read(content));
        }
        if (use == Use.SIGNATURE) {
            // Only the ink: the paper it was signed on becomes see-through, its empty margins cut away.
            image = SignatureInk.cleanAndTrim(image);
        }
        return new Prepared(use.output == ImageType.JPEG ? jpeg(image) : png(image), use.output);
    }

    // ---------------------------------------------------------------------

    private static BufferedImage decode(byte[] content, String what) {
        String unreadable = "This %s could not be read. Save it as an ordinary JPEG or PNG and try again."
                .formatted(what);
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new BusinessRuleException(unreadable);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels > MAX_PIXELS || pixels <= 0) {
                    throw new BusinessRuleException(
                            "The %s is too large in pixels. Use a picture under 40 megapixels.".formatted(what));
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new BusinessRuleException(unreadable);
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof BusinessRuleException rule) {
                throw rule;
            }
            // Corrupt data, or a JPEG kind the standard reader does not handle (CMYK).
            throw new BusinessRuleException(unreadable);
        }
    }

    /** Halving steps, then one final step: smoother than a single big jump. */
    private static BufferedImage scaleDown(BufferedImage image, int maxSide) {
        int longest = Math.max(image.getWidth(), image.getHeight());
        if (longest <= maxSide) {
            return image;
        }
        double scale = (double) maxSide / longest;
        int targetW = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(image.getHeight() * scale));

        BufferedImage current = image;
        int w = image.getWidth();
        int h = image.getHeight();
        do {
            w = Math.max(targetW, w / 2);
            h = Math.max(targetH, h / 2);
            current = draw(current, w, h);
        } while (w != targetW || h != targetH);
        return current;
    }

    private static BufferedImage draw(BufferedImage source, int width, int height) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    /**
     * Turns a picture the way its EXIF orientation (1-8) says it should be
     * shown. 1, or anything unknown, leaves it as it is.
     */
    static BufferedImage upright(BufferedImage source, int orientation) {
        if (orientation < 2 || orientation > 8) {
            return source;
        }
        int w = source.getWidth();
        int h = source.getHeight();
        boolean swaps = orientation >= 5;
        BufferedImage target = new BufferedImage(swaps ? h : w, swaps ? w : h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < target.getHeight(); y++) {
            for (int x = 0; x < target.getWidth(); x++) {
                int sx;
                int sy;
                switch (orientation) {
                    case 2 -> { sx = w - 1 - x; sy = y; }
                    case 3 -> { sx = w - 1 - x; sy = h - 1 - y; }
                    case 4 -> { sx = x; sy = h - 1 - y; }
                    case 5 -> { sx = y; sy = x; }
                    case 6 -> { sx = y; sy = h - 1 - x; }
                    case 7 -> { sx = w - 1 - y; sy = h - 1 - x; }
                    default -> { sx = w - 1 - y; sy = x; }   // 8
                }
                target.setRGB(x, y, source.getRGB(sx, sy));
            }
        }
        return target;
    }

    /** A JPEG has no transparency: what was see-through becomes white, as on paper. */
    private static byte[] jpeg(BufferedImage image) {
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(image, 0, 0, null);
        } finally {
            g.dispose();
        }
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
            writer.setOutput(stream);
            writer.write(null, new IIOImage(rgb, null, null), param);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not save the picture", exception);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static byte[] png(BufferedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not save the picture", exception);
        }
        return out.toByteArray();
    }
}

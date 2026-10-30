package com.schoolmanagement.common.storage;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** Real, decodable images for upload tests. */
public final class TestImages {

    /** Text placed in a test photo's EXIF block, to show that it does not survive. */
    public static final String EXIF_MARKER = "HOME-GPS-12.30N-76.65E";

    private TestImages() {
    }

    /** A signature photographed on paper of this colour: a pen stroke across the middle and one down. */
    public static BufferedImage signature(Color paper, Color pen) {
        BufferedImage image = new BufferedImage(200, 80, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(paper);
        g.fillRect(0, 0, 200, 80);
        g.setColor(pen);
        g.setStroke(new java.awt.BasicStroke(5));
        g.drawLine(20, 40, 180, 40);
        g.drawLine(60, 15, 60, 65);
        g.dispose();
        return image;
    }

    /** A PNG, left half red and right half blue, with one see-through pixel at (0,0). */
    public static byte[] png(int width, int height) {
        BufferedImage image = halves(width, height, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0x00FFFFFF);
        return write(image, "png");
    }

    /** A JPEG, left half red and right half blue. */
    public static byte[] jpeg(int width, int height) {
        return write(halves(width, height, BufferedImage.TYPE_INT_RGB), "jpeg");
    }

    /**
     * A JPEG carrying an EXIF block the way a phone writes one: an orientation
     * tag, a GPS section, and {@link #EXIF_MARKER} in the block's data.
     */
    public static byte[] jpegWithExif(int width, int height, int orientation) {
        byte[] plain = jpeg(width, height);
        ByteArrayOutputStream tiff = new ByteArrayOutputStream();
        // Big-endian TIFF header; first directory at offset 8.
        tiff.writeBytes(new byte[] {'M', 'M', 0, 42, 0, 0, 0, 8});
        // Directory 0: two entries -- orientation, and a pointer to the GPS directory at 38.
        tiff.writeBytes(new byte[] {0, 2});
        tiff.writeBytes(new byte[] {0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0});
        tiff.writeBytes(new byte[] {(byte) 0x88, 0x25, 0, 4, 0, 0, 0, 1, 0, 0, 0, 38});
        tiff.writeBytes(new byte[] {0, 0, 0, 0});
        // GPS directory: latitude reference "N".
        tiff.writeBytes(new byte[] {0, 1});
        tiff.writeBytes(new byte[] {0, 1, 0, 2, 0, 0, 0, 2, 'N', 0, 0, 0});
        tiff.writeBytes(new byte[] {0, 0, 0, 0});
        tiff.writeBytes(EXIF_MARKER.getBytes(StandardCharsets.US_ASCII));

        byte[] payload = concat("Exif\0\0".getBytes(StandardCharsets.US_ASCII), tiff.toByteArray());
        int length = payload.length + 2;
        byte[] segment = concat(new byte[] {(byte) 0xFF, (byte) 0xE1, (byte) (length >> 8), (byte) length}, payload);

        // Straight after the start-of-image marker, where cameras put it.
        return concat(concat(new byte[] {plain[0], plain[1]}, segment), java.util.Arrays.copyOfRange(plain, 2, plain.length));
    }

    /** Only a PNG signature and header claiming these dimensions: no picture data at all. */
    public static byte[] pngHeaderOnly(int width, int height) {
        byte[] ihdr = {
                'I', 'H', 'D', 'R',
                (byte) (width >> 24), (byte) (width >> 16), (byte) (width >> 8), (byte) width,
                (byte) (height >> 24), (byte) (height >> 16), (byte) (height >> 8), (byte) height,
                8, 2, 0, 0, 0};
        CRC32 crc = new CRC32();
        crc.update(ihdr);
        long c = crc.getValue();
        return concat(concat(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13}, ihdr),
                new byte[] {(byte) (c >> 24), (byte) (c >> 16), (byte) (c >> 8), (byte) c});
    }

    /** Whether a byte sequence appears anywhere in a file. */
    public static boolean contains(byte[] haystack, String text) {
        byte[] needle = text.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    public static BufferedImage read(byte[] content) {
        try {
            return ImageIO.read(new java.io.ByteArrayInputStream(content));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static BufferedImage halves(int width, int height, int type) {
        BufferedImage image = new BufferedImage(width, height, type);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, width / 2, height);
        g.setColor(Color.BLUE);
        g.fillRect(width / 2, 0, width - width / 2, height);
        g.dispose();
        return image;
    }

    private static byte[] write(BufferedImage image, String format) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, format, out);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return out.toByteArray();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}

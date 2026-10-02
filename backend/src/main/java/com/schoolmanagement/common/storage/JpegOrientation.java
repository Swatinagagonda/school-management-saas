package com.schoolmanagement.common.storage;

/**
 * Reads the one EXIF value a re-saved photo still needs: which way up it is.
 *
 * <p>Only the orientation tag (0x0112) in the first image directory is read,
 * by walking the JPEG's markers. Every offset is checked against the length,
 * so a malformed or hostile file yields "1" (as it is), never an exception.
 */
final class JpegOrientation {

    private static final int TAG_ORIENTATION = 0x0112;

    private JpegOrientation() {
    }

    /** 1 to 8 from the photo's EXIF data, or 1 when there is none. */
    static int read(byte[] jpeg) {
        try {
            return find(jpeg);
        } catch (IndexOutOfBoundsException malformed) {
            return 1;
        }
    }

    private static int find(byte[] b) {
        if (b.length < 4 || (b[0] & 0xFF) != 0xFF || (b[1] & 0xFF) != 0xD8) {
            return 1;
        }
        int i = 2;
        while (i + 4 <= b.length) {
            if ((b[i] & 0xFF) != 0xFF) {
                return 1;
            }
            int marker = b[i + 1] & 0xFF;
            if (marker == 0xDA || marker == 0xD9) {
                return 1;   // image data begins; no EXIF before it
            }
            int length = u16(b, i + 2, false);
            if (length < 2) {
                return 1;
            }
            if (marker == 0xE1 && length >= 8
                    && b[i + 4] == 'E' && b[i + 5] == 'x' && b[i + 6] == 'i' && b[i + 7] == 'f') {
                return fromTiff(b, i + 10, i + 2 + length);
            }
            i += 2 + length;
        }
        return 1;
    }

    /** @param tiff where the TIFF header starts; @param end where the APP1 segment ends */
    private static int fromTiff(byte[] b, int tiff, int end) {
        boolean little;
        if (b[tiff] == 'I' && b[tiff + 1] == 'I') {
            little = true;
        } else if (b[tiff] == 'M' && b[tiff + 1] == 'M') {
            little = false;
        } else {
            return 1;
        }
        int ifd = tiff + (int) u32(b, tiff + 4, little);
        if (ifd < tiff || ifd + 2 > end) {
            return 1;
        }
        int entries = u16(b, ifd, little);
        for (int n = 0; n < entries; n++) {
            int entry = ifd + 2 + n * 12;
            if (entry + 12 > end) {
                return 1;
            }
            if (u16(b, entry, little) == TAG_ORIENTATION) {
                int value = u16(b, entry + 8, little);
                return value >= 1 && value <= 8 ? value : 1;
            }
        }
        return 1;
    }

    private static int u16(byte[] b, int at, boolean little) {
        int first = b[at] & 0xFF;
        int second = b[at + 1] & 0xFF;
        return little ? first | (second << 8) : (first << 8) | second;
    }

    private static long u32(byte[] b, int at, boolean little) {
        long value = 0;
        for (int k = 0; k < 4; k++) {
            int shift = little ? 8 * k : 8 * (3 - k);
            value |= (long) (b[at + k] & 0xFF) << shift;
        }
        return value;
    }
}

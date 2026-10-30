package com.schoolmanagement.common.pdf;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Map;

/**
 * The Noto fonts the server's PDFs are written in: English, Kannada and
 * Devanagari (Hindi, Marathi, Sanskrit), regular and bold. Read once from the
 * classpath and shared; each document embeds only the letters it uses.
 */
public final class PdfFonts {

    /** Which font a stretch of text needs. */
    public enum Script {
        LATIN("NotoSans"),
        KANNADA("NotoSansKannada"),
        DEVANAGARI("NotoSansDevanagari");

        private final String family;

        Script(String family) {
            this.family = family;
        }

        /** The script of one character, or null for one any font can carry (a space, a joiner). */
        static Script of(int codePoint) {
            if (Character.isWhitespace(codePoint) || codePoint == 0x200C || codePoint == 0x200D) {
                return null;
            }
            if (codePoint >= 0x0C80 && codePoint <= 0x0CFF) {
                return KANNADA;
            }
            if ((codePoint >= 0x0900 && codePoint <= 0x097F) || (codePoint >= 0xA8E0 && codePoint <= 0xA8FF)
                    || (codePoint >= 0x1CD0 && codePoint <= 0x1CFF)) {
                return DEVANAGARI;
            }
            return LATIN;
        }
    }

    private static final Map<Script, byte[]> REGULAR = new EnumMap<>(Script.class);
    private static final Map<Script, byte[]> BOLD = new EnumMap<>(Script.class);
    private static final Map<Script, Font> AWT_REGULAR = new EnumMap<>(Script.class);
    private static final Map<Script, Font> AWT_BOLD = new EnumMap<>(Script.class);

    static {
        for (Script script : Script.values()) {
            REGULAR.put(script, read(script.family + "-Regular.ttf"));
            BOLD.put(script, read(script.family + "-Bold.ttf"));
            AWT_REGULAR.put(script, awt(REGULAR.get(script)));
            AWT_BOLD.put(script, awt(BOLD.get(script)));
        }
    }

    private PdfFonts() {
    }

    /** The font file, for embedding in a document. */
    static byte[] file(Script script, boolean bold) {
        return (bold ? BOLD : REGULAR).get(script);
    }

    /** The same font for Java's text engine, which joins Indian letters correctly, at a size in points. */
    static Font awt(Script script, boolean bold, float size) {
        return (bold ? AWT_BOLD : AWT_REGULAR).get(script).deriveFont(size);
    }

    private static byte[] read(String name) {
        try (InputStream in = PdfFonts.class.getResourceAsStream("/fonts/" + name)) {
            if (in == null) {
                throw new IllegalStateException("Font missing from the build: " + name);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Font awt(byte[] file) {
        try {
            return Font.createFont(Font.TRUETYPE_FONT, new java.io.ByteArrayInputStream(file));
        } catch (FontFormatException | IOException e) {
            throw new IllegalStateException("A bundled font could not be read", e);
        }
    }
}

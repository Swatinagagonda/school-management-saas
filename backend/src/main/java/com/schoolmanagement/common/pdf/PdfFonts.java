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

    /**
     * A typeface, in English, Kannada and Devanagari alike (2026-12-03: the ID card style editor's font choice).
     * Every PDF uses Noto Sans unless it says otherwise; each family is read when first used.
     */
    public enum Family {
        NOTO_SANS("NotoSans"),
        NOTO_SERIF("NotoSerif");

        private final String prefix;

        Family(String prefix) {
            this.prefix = prefix;
        }

        String file(Script script, boolean bold) {
            return prefix + script.suffix + (bold ? "-Bold.ttf" : "-Regular.ttf");
        }
    }

    /** Which font a stretch of text needs. */
    public enum Script {
        LATIN(""),
        KANNADA("Kannada"),
        DEVANAGARI("Devanagari");

        private final String suffix;

        Script(String suffix) {
            this.suffix = suffix;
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

    /** One loaded font: the file for embedding, and the same for Java's text engine. */
    private record Loaded(byte[] file, Font awt) {
    }

    private static final Map<String, Loaded> LOADED = new java.util.concurrent.ConcurrentHashMap<>();

    static {
        // Noto Sans is read at start, as before: every PDF needs it.
        for (Script script : Script.values()) {
            loaded(Family.NOTO_SANS, script, false);
            loaded(Family.NOTO_SANS, script, true);
        }
    }

    private PdfFonts() {
    }

    private static Loaded loaded(Family family, Script script, boolean bold) {
        return LOADED.computeIfAbsent(family.file(script, bold), name -> {
            byte[] file = read(name);
            return new Loaded(file, awt(file));
        });
    }

    /** The font file, for embedding in a document. */
    static byte[] file(Script script, boolean bold) {
        return file(Family.NOTO_SANS, script, bold);
    }

    static byte[] file(Family family, Script script, boolean bold) {
        return loaded(family, script, bold).file();
    }

    /** The same font for Java's text engine, which joins Indian letters correctly, at a size in points. */
    static Font awt(Script script, boolean bold, float size) {
        return awt(Family.NOTO_SANS, script, bold, size);
    }

    static Font awt(Family family, Script script, boolean bold, float size) {
        return loaded(family, script, bold).awt().deriveFont(size);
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

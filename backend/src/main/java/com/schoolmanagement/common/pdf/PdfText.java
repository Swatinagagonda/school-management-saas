package com.schoolmanagement.common.pdf;

import com.schoolmanagement.common.pdf.PdfFonts.Script;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;

import java.awt.Color;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.PathIterator;
import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Writes text on a PDF page in any of the bundled scripts.
 *
 * <p>Kannada and Devanagari letters change shape and join each other, which
 * PDFBox alone cannot do. So every line is shaped by Java's own text engine
 * and drawn as outlines, which look the same on every printer, and the same
 * words are laid underneath as invisible text, so the PDF can still be
 * searched and copied from.
 */
public final class PdfText {

    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    private static final String ELLIPSIS = "…";

    private final PDDocument document;
    private final PdfFonts.Family family;
    private final Map<Script, PDType0Font> hiddenRegular = new EnumMap<>(Script.class);
    private final Map<Script, PDType0Font> hiddenBold = new EnumMap<>(Script.class);

    public PdfText(PDDocument document) {
        this(document, PdfFonts.Family.NOTO_SANS);
    }

    /** Text in this typeface (2026-12-03: an ID card style's font); Kannada and Devanagari in the same family. */
    public PdfText(PDDocument document, PdfFonts.Family family) {
        this.document = document;
        this.family = family;
    }

    /** How wide a line would be, in points. */
    public float width(String text, float size, boolean bold) {
        float width = 0;
        for (Run run : runs(text)) {
            width += (float) glyphs(run, size, bold).getLogicalBounds().getWidth();
        }
        return width;
    }

    /** Draws a line with its baseline at (x, y); returns its width. */
    public float draw(PDPageContentStream page, String text, float x, float y, float size, boolean bold, Color color)
            throws IOException {
        float at = x;
        page.setNonStrokingColor(color);
        for (Run run : runs(text)) {
            GlyphVector glyphs = glyphs(run, size, bold);
            fill(page, glyphs, at, y);
            hidden(page, run, at, y, size, bold);
            at += (float) glyphs.getLogicalBounds().getWidth();
        }
        return at - x;
    }

    /**
     * Draws a line no wider than {@code maxWidth}: smaller, down to
     * {@code minSize}, and then cut short with "…" if it still does not fit.
     */
    public void drawFitted(PDPageContentStream page, String text, float x, float y, float maxWidth,
                           float size, float minSize, boolean bold, Color color) throws IOException {
        float fitted = size;
        while (fitted > minSize && width(text, fitted, bold) > maxWidth) {
            fitted -= 0.25f;
        }
        String shown = text;
        if (width(shown, fitted, bold) > maxWidth) {
            int[] codePoints = text.codePoints().toArray();
            int keep = codePoints.length;
            do {
                keep--;
                shown = new String(codePoints, 0, keep).stripTrailing() + ELLIPSIS;
            } while (keep > 1 && width(shown, fitted, bold) > maxWidth);
        }
        draw(page, shown, x, y, fitted, bold, color);
    }

    /** Text laid out for a box: one or two lines, and the size they are written at. */
    public record Lines(List<String> lines, float size) {
    }

    /**
     * Lays out text that must not be cut short if it can be helped, such as
     * a name: on one line, a little smaller if need be; else on two lines,
     * broken between words, down to {@code minSize}. Only if even that fails
     * is the second line cut short, by {@link #drawFitted}.
     */
    public Lines layout(String text, float maxWidth, float size, float minSize, boolean bold) {
        return layout(text, maxWidth, size, minSize, bold, 2);
    }

    /** As {@link #layout(String, float, float, float, boolean)}, on up to {@code maxLines} lines. */
    public Lines layout(String text, float maxWidth, float size, float minSize, boolean bold, int maxLines) {
        for (float s = size; s >= size * 0.85f; s -= 0.25f) {
            if (width(text, s, bold) <= maxWidth) {
                return new Lines(List.of(text), s);
            }
        }
        String[] words = text.strip().split("\\s+");
        for (float s = size * 0.9f; s >= minSize; s -= 0.25f) {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                String longer = line.isEmpty() ? word : line + " " + word;
                if (width(longer, s, bold) <= maxWidth || line.isEmpty()) {
                    line.setLength(0);
                    line.append(longer);
                } else {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                }
            }
            lines.add(line.toString());
            final float tried = s;
            if (lines.size() <= maxLines && lines.stream().allMatch(l -> width(l, tried, bold) <= maxWidth)) {
                return new Lines(lines, s);
            }
        }
        // Too long even then: full lines, and the rest on the last one, cut short when drawn.
        List<String> lines = new ArrayList<>();
        int i = 0;
        while (lines.size() < maxLines - 1 && i < words.length) {
            StringBuilder line = new StringBuilder();
            while (i < words.length && width((line.isEmpty() ? "" : line + " ") + words[i], minSize, bold) <= maxWidth) {
                line.append(line.isEmpty() ? "" : " ").append(words[i++]);
            }
            if (line.isEmpty()) {
                break;
            }
            lines.add(line.toString());
        }
        if (i < words.length) {
            lines.add(String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length)));
        }
        return lines.isEmpty() ? new Lines(List.of(text), minSize) : new Lines(lines, minSize);
    }

    /** Draws laid-out lines, the first with its baseline at y; returns the last line's baseline. */
    public float draw(PDPageContentStream page, Lines lines, float x, float y, float maxWidth, float lineHeight,
                      boolean bold, Color color) throws IOException {
        float at = y;
        for (int i = 0; i < lines.lines().size(); i++) {
            if (i > 0) {
                at -= lineHeight;
            }
            drawFitted(page, lines.lines().get(i), x, at, maxWidth, lines.size(), lines.size(), bold, color);
        }
        return at;
    }

    // =====================================================================

    /** A stretch of text in one script. Spaces and joiners stay with the letters around them. */
    record Run(Script script, String text) {
    }

    static List<Run> runs(String text) {
        List<Run> runs = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        Script script = null;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            Script next = Script.of(codePoint);
            if (next != null && script != null && next != script) {
                runs.add(new Run(script, current.toString()));
                current.setLength(0);
            }
            if (next != null) {
                script = next;
            }
            current.appendCodePoint(codePoint);
            i += Character.charCount(codePoint);
        }
        if (!current.isEmpty()) {
            runs.add(new Run(script == null ? Script.LATIN : script, current.toString()));
        }
        return runs;
    }

    private GlyphVector glyphs(Run run, float size, boolean bold) {
        Font font = PdfFonts.awt(family, run.script(), bold, size);
        char[] chars = run.text().toCharArray();
        return font.layoutGlyphVector(CONTEXT, chars, 0, chars.length, Font.LAYOUT_LEFT_TO_RIGHT);
    }

    /** The shaped letters as filled outlines. Java's y runs down the page, PDF's up. */
    private static void fill(PDPageContentStream page, GlyphVector glyphs, float x, float y) throws IOException {
        PathIterator path = glyphs.getOutline().getPathIterator(null);
        float[] c = new float[6];
        float lastX = 0;
        float lastY = 0;
        boolean any = false;
        while (!path.isDone()) {
            switch (path.currentSegment(c)) {
                case PathIterator.SEG_MOVETO -> {
                    page.moveTo(x + c[0], y - c[1]);
                    lastX = c[0];
                    lastY = c[1];
                    any = true;
                }
                case PathIterator.SEG_LINETO -> {
                    page.lineTo(x + c[0], y - c[1]);
                    lastX = c[0];
                    lastY = c[1];
                }
                case PathIterator.SEG_QUADTO -> {
                    // A quadratic curve as the cubic PDF draws.
                    float c1x = lastX + 2f / 3f * (c[0] - lastX);
                    float c1y = lastY + 2f / 3f * (c[1] - lastY);
                    float c2x = c[2] + 2f / 3f * (c[0] - c[2]);
                    float c2y = c[3] + 2f / 3f * (c[1] - c[3]);
                    page.curveTo(x + c1x, y - c1y, x + c2x, y - c2y, x + c[2], y - c[3]);
                    lastX = c[2];
                    lastY = c[3];
                }
                case PathIterator.SEG_CUBICTO -> {
                    page.curveTo(x + c[0], y - c[1], x + c[2], y - c[3], x + c[4], y - c[5]);
                    lastX = c[4];
                    lastY = c[5];
                }
                case PathIterator.SEG_CLOSE -> page.closePath();
                default -> throw new IllegalStateException("Unknown path segment");
            }
            path.next();
        }
        if (any) {
            page.fill();
        }
    }

    /**
     * The same words, invisible, for search and copy. A character the font
     * cannot write is left out of this layer only; the page itself is
     * unaffected.
     */
    private void hidden(PDPageContentStream page, Run run, float x, float y, float size, boolean bold)
            throws IOException {
        PDType0Font font = hiddenFont(run.script(), bold);
        String text = run.text();
        try {
            font.encode(text);
        } catch (IllegalArgumentException | IOException e) {
            return;
        }
        page.saveGraphicsState();
        page.beginText();
        page.setRenderingMode(RenderingMode.NEITHER);
        page.setFont(font, size);
        page.newLineAtOffset(x, y);
        page.showText(text);
        page.endText();
        page.restoreGraphicsState();
    }

    private PDType0Font hiddenFont(Script script, boolean bold) throws IOException {
        Map<Script, PDType0Font> cache = bold ? hiddenBold : hiddenRegular;
        PDType0Font font = cache.get(script);
        if (font == null) {
            // PDFBox would join Devanagari letters itself, partly, and scramble the copied words:
            // this layer only needs each character as it is.
            TrueTypeFont file = new TTFParser().parse(new RandomAccessReadBuffer(PdfFonts.file(family, script, bold)));
            file.setEnableGsub(false);
            font = PDType0Font.load(document, file, true);
            cache.put(script, font);
        }
        return font;
    }
}

package com.schoolmanagement.common.storage;

import java.awt.image.BufferedImage;

/**
 * Keeps the ink of a signature and makes the paper see-through, so a
 * signature photographed on grey or off-white paper prints as ink alone
 * (owner, 2026-10-30).
 *
 * <p>How bright the paper is gets measured area by area -- a phone photo is
 * lighter in the middle than at the edges -- and every pixel close to that is
 * dropped. Pixels well darker than the paper are kept as they are, with a soft
 * edge between, so pen strokes stay smooth. What is already see-through counts
 * as paper and stays so: cleaning a cleaned signature changes nothing.
 */
public final class SignatureInk {

    /** Up to this much darker than the paper is still paper (shadow, grain). */
    private static final double PAPER_BAND = 0.18;
    /** From this much darker it is ink, fully. Between the two: a soft edge. */
    private static final double INK_FROM = 0.42;
    /** Areas the paper is measured in, across the longer side: small, so uneven light is followed closely. */
    private static final int AREAS = 16;
    /**
     * The paper in an area is its pixel three quarters of the way up in
     * brightness: still paper while ink covers less than three quarters of
     * the area, and clear of the odd bright glint.
     */
    private static final double PAPER_PERCENTILE = 0.75;

    private SignatureInk() {
    }

    public static BufferedImage clean(BufferedImage source) {
        int w = source.getWidth();
        int h = source.getHeight();
        int[] light = new int[w * h];
        int[] argb = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = source.getRGB(x, y);
                argb[y * w + x] = p;
                light[y * w + x] = (p >>> 24) < 16 ? 255 : luminance(p);
            }
        }

        int cell = Math.max(8, (int) Math.ceil(Math.max(w, h) / (double) AREAS));
        int cols = (w + cell - 1) / cell;
        int rows = (h + cell - 1) / cell;
        int[][] paper = new int[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                paper[r][c] = paperLevel(light, w, c * cell, r * cell, Math.min(w, (c + 1) * cell), Math.min(h, (r + 1) * cell));
            }
        }

        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = argb[y * w + x];
                int alpha = p >>> 24;
                if (alpha < 16) {
                    out.setRGB(x, y, 0);
                    continue;
                }
                double level = paperAt(paper, cell, x, y);
                double darker = level <= 0 ? 1 : (level - light[y * w + x]) / level;
                double ink = Math.clamp((darker - PAPER_BAND) / (INK_FROM - PAPER_BAND), 0, 1);
                int a = (int) Math.round(alpha * ink);
                out.setRGB(x, y, a == 0 ? 0 : (a << 24) | (p & 0xFFFFFF));
            }
        }
        return out;
    }

    /**
     * The ink with the empty paper around it cut away, and a little room
     * left: a signature photographed with wide margins then fills its space
     * on a card instead of printing small in the middle of it.
     */
    public static BufferedImage cleanAndTrim(BufferedImage source) {
        BufferedImage clean = clean(source);
        int w = clean.getWidth();
        int h = clean.getHeight();
        int left = w;
        int top = h;
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((clean.getRGB(x, y) >>> 24) > 40) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        if (right < 0) {
            return clean;
        }
        int pad = Math.max(2, Math.max(right - left, bottom - top) / 30);
        left = Math.max(0, left - pad);
        top = Math.max(0, top - pad);
        right = Math.min(w - 1, right + pad);
        bottom = Math.min(h - 1, bottom + pad);
        return clean.getSubimage(left, top, right - left + 1, bottom - top + 1);
    }

    /** The paper in one area (see {@link #PAPER_PERCENTILE}). */
    private static int paperLevel(int[] light, int w, int x0, int y0, int x1, int y1) {
        int[] counts = new int[256];
        int n = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                counts[light[y * w + x]]++;
                n++;
            }
        }
        int seen = 0;
        int target = (int) Math.ceil(n * PAPER_PERCENTILE);
        for (int v = 0; v < 256; v++) {
            seen += counts[v];
            if (seen >= target) {
                return v;
            }
        }
        return 255;
    }

    /**
     * The paper level at a pixel, blended from the areas around it, so area
     * edges do not show. Between the outer areas and the photo's edge the
     * trend is carried on rather than held flat: a photo that darkens towards
     * its edges (a lamp's shadow) then loses that shadow too (owner, 2026-11-07).
     */
    private static double paperAt(int[][] paper, int cell, int x, int y) {
        int rows = paper.length;
        int cols = paper[0].length;
        double fx = (x + 0.5) / cell - 0.5;
        double fy = (y + 0.5) / cell - 0.5;
        int c0 = Math.clamp((int) Math.floor(fx), 0, Math.max(0, cols - 2));
        int r0 = Math.clamp((int) Math.floor(fy), 0, Math.max(0, rows - 2));
        int c1 = Math.min(cols - 1, c0 + 1);
        int r1 = Math.min(rows - 1, r0 + 1);
        double tx = c1 == c0 ? 0 : Math.clamp(fx - c0, -0.5, 1.5);
        double ty = r1 == r0 ? 0 : Math.clamp(fy - r0, -0.5, 1.5);
        double top = paper[r0][c0] * (1 - tx) + paper[r0][c1] * tx;
        double bottom = paper[r1][c0] * (1 - tx) + paper[r1][c1] * tx;
        return Math.clamp(top * (1 - ty) + bottom * ty, 0, 255);
    }

    private static int luminance(int p) {
        int r = (p >> 16) & 0xFF;
        int g = (p >> 8) & 0xFF;
        int b = p & 0xFF;
        return (int) Math.round(0.299 * r + 0.587 * g + 0.114 * b);
    }
}

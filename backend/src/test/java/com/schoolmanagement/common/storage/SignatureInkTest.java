package com.schoolmanagement.common.storage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

/** A signature keeps its ink; the paper it was signed on becomes see-through. */
@DisplayName("Signature ink")
class SignatureInkTest {

    private static int alpha(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) >>> 24;
    }

    @Test
    @DisplayName("grey paper goes, the ink stays, in its own colour")
    void greyPaper() {
        BufferedImage clean = SignatureInk.clean(TestImages.signature(new Color(170, 170, 168), new Color(25, 30, 60)));
        assertThat(alpha(clean, 5, 5)).isZero();
        assertThat(alpha(clean, 190, 75)).isZero();
        assertThat(alpha(clean, 120, 40)).isEqualTo(255);
        assertThat(new Color(clean.getRGB(120, 40), true)).isEqualTo(new Color(25, 30, 60, 255));
    }

    @Test
    @DisplayName("a phone photo, lighter in the middle than at the edges: all the paper goes, all the ink stays")
    void unevenLight() {
        BufferedImage photo = new BufferedImage(300, 120, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 120; y++) {
            for (int x = 0; x < 300; x++) {
                // 235 in the middle, 135 in the corners.
                double far = Math.hypot((x - 150) / 150.0, (y - 60) / 60.0) / Math.sqrt(2);
                int v = (int) Math.round(235 - 100 * far);
                photo.setRGB(x, y, new Color(v, v, v).getRGB());
            }
        }
        Graphics2D g = photo.createGraphics();
        g.setColor(new Color(20, 20, 40));
        g.setStroke(new BasicStroke(4));
        g.drawLine(5, 60, 295, 60);
        g.dispose();

        BufferedImage clean = SignatureInk.clean(photo);
        assertThat(alpha(clean, 150, 20)).as("bright middle paper").isZero();
        assertThat(alpha(clean, 3, 3)).as("dim corner paper").isZero();
        assertThat(alpha(clean, 296, 116)).as("dim corner paper").isZero();
        assertThat(alpha(clean, 150, 60)).as("ink in the middle").isEqualTo(255);
        assertThat(alpha(clean, 8, 60)).as("ink at the dim edge").isEqualTo(255);
    }

    @Test
    @DisplayName("a photo whose edges fall into a lamp's shadow: the shadow at the edges goes too, the ink stays")
    void shadowAtTheEdges() {
        BufferedImage photo = new BufferedImage(900, 320, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 320; y++) {
            for (int x = 0; x < 900; x++) {
                // 250 in the middle, falling fast to 100 in the corners.
                double dx = (x - 450) / 450.0;
                double dy = (y - 160) / 160.0;
                int v = (int) Math.round(250 * (1 - 0.6 * (dx * dx + dy * dy) / 2));
                photo.setRGB(x, y, new Color(v, v, v).getRGB());
            }
        }
        Graphics2D g = photo.createGraphics();
        g.setColor(new Color(60, 60, 140));
        g.setStroke(new BasicStroke(3));
        g.drawLine(100, 160, 800, 160);
        g.dispose();

        BufferedImage clean = SignatureInk.clean(photo);
        for (int x = 0; x < 900; x += 10) {
            assertThat(alpha(clean, x, 0)).as("shadow on the top edge at x=%d", x).isLessThanOrEqualTo(40);
            assertThat(alpha(clean, x, 319)).as("shadow on the bottom edge at x=%d", x).isLessThanOrEqualTo(40);
        }
        for (int y = 0; y < 320; y += 10) {
            assertThat(alpha(clean, 0, y)).as("shadow on the left edge at y=%d", y).isLessThanOrEqualTo(40);
            assertThat(alpha(clean, 899, y)).as("shadow on the right edge at y=%d", y).isLessThanOrEqualTo(40);
        }
        assertThat(alpha(clean, 450, 160)).as("ink in the middle").isEqualTo(255);
        assertThat(alpha(clean, 105, 160)).as("ink near the shadowed end").isEqualTo(255);
    }

    @Test
    @DisplayName("a light blue pen on white paper is still kept")
    void lightPen() {
        BufferedImage clean = SignatureInk.clean(TestImages.signature(new Color(248, 248, 248), new Color(90, 140, 220)));
        assertThat(alpha(clean, 5, 5)).isZero();
        assertThat(alpha(clean, 120, 40)).isGreaterThan(200);
    }

    @Test
    @DisplayName("the empty paper round the ink is cut away, keeping a little room")
    void trimmed() {
        BufferedImage wide = new BufferedImage(600, 300, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = wide.createGraphics();
        g.setColor(new Color(175, 175, 172));
        g.fillRect(0, 0, 600, 300);
        g.setColor(new Color(20, 25, 60));
        g.setStroke(new BasicStroke(6));
        g.drawLine(250, 150, 350, 150);
        g.dispose();

        BufferedImage trimmed = SignatureInk.cleanAndTrim(wide);
        // About the stroke's own size (100 x 6), not the photo's (600 x 300).
        assertThat(trimmed.getWidth()).isBetween(100, 120);
        assertThat(trimmed.getHeight()).isBetween(6, 20);
        assertThat(alpha(trimmed, trimmed.getWidth() / 2, trimmed.getHeight() / 2)).isEqualTo(255);
        // Nothing but paper: nothing to cut to, so it comes back see-through, whole.
        BufferedImage blank = SignatureInk.cleanAndTrim(TestImages.signature(new Color(200, 200, 200), new Color(200, 200, 200)));
        assertThat(blank.getWidth()).isEqualTo(200);
        assertThat(alpha(blank, 100, 40)).isZero();
    }

    @Test
    @DisplayName("a signature already on a clear background is left as it is; cleaning twice is the same as once")
    void alreadyClean() {
        BufferedImage once = SignatureInk.clean(TestImages.signature(new Color(170, 170, 168), new Color(60, 90, 160)));
        BufferedImage twice = SignatureInk.clean(once);
        for (int[] at : new int[][] {{5, 5}, {120, 40}, {60, 20}, {150, 70}}) {
            assertThat(twice.getRGB(at[0], at[1])).as("pixel %d,%d", at[0], at[1]).isEqualTo(once.getRGB(at[0], at[1]));
        }
        assertThat(alpha(twice, 120, 40)).isEqualTo(255);
    }
}

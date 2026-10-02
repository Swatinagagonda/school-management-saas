package com.schoolmanagement.common.storage;

import com.schoolmanagement.common.error.BusinessRuleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Re-saving uploads so only the picture is kept (Phase 16 review, finding 4). */
@DisplayName("Image preparation")
class ImagePreparerTest {

    private static boolean reddish(int rgb) {
        Color c = new Color(rgb);
        return c.getRed() > 150 && c.getBlue() < 100;
    }

    private static boolean bluish(int rgb) {
        Color c = new Color(rgb);
        return c.getBlue() > 150 && c.getRed() < 100;
    }

    @Test
    @DisplayName("a phone photo loses its camera data, GPS included")
    void stripsMetadata() {
        byte[] upload = TestImages.jpegWithExif(40, 20, 1);
        assertThat(TestImages.contains(upload, "Exif")).isTrue();
        assertThat(TestImages.contains(upload, TestImages.EXIF_MARKER)).isTrue();

        ImagePreparer.Prepared photo = ImagePreparer.prepare(upload, ImagePreparer.Use.PHOTO, "photo");

        assertThat(photo.type()).isEqualTo(ImageType.JPEG);
        assertThat(TestImages.contains(photo.content(), "Exif")).isFalse();
        assertThat(TestImages.contains(photo.content(), TestImages.EXIF_MARKER)).isFalse();
    }

    @Test
    @DisplayName("a photo tagged to be turned is saved the right way up")
    void turnsUpright() {
        // Stored 40 wide by 20 high, red on the left; tag 6 says "turn 90 degrees clockwise".
        byte[] upload = TestImages.jpegWithExif(40, 20, 6);

        BufferedImage image = TestImages.read(ImagePreparer.prepare(upload, ImagePreparer.Use.PHOTO, "photo").content());

        assertThat(image.getWidth()).isEqualTo(20);
        assertThat(image.getHeight()).isEqualTo(40);
        // Turned clockwise, the left (red) half is now on top.
        assertThat(reddish(image.getRGB(10, 5))).isTrue();
        assertThat(bluish(image.getRGB(10, 35))).isTrue();
    }

    @Test
    @DisplayName("every orientation tag is undone the right way")
    void allOrientations() {
        BufferedImage source = new BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB);
        // a b c
        // d e f
        int[] px = {1, 2, 3, 4, 5, 6};
        for (int i = 0; i < 6; i++) {
            source.setRGB(i % 3, i / 3, 0xFF000000 | px[i]);
        }
        String[] expected = {
                null,
                "abc/def",           // 1
                "cba/fed",           // 2 mirrored
                "fed/cba",           // 3 half turn
                "def/abc",           // 4 flipped
                "ad/be/cf",          // 5 transposed
                "da/eb/fc",          // 6 quarter turn clockwise
                "fc/eb/da",          // 7 transverse
                "cf/be/ad"};         // 8 quarter turn anticlockwise
        for (int orientation = 1; orientation <= 8; orientation++) {
            BufferedImage turned = ImagePreparer.upright(source, orientation);
            StringBuilder grid = new StringBuilder();
            for (int y = 0; y < turned.getHeight(); y++) {
                if (y > 0) {
                    grid.append('/');
                }
                for (int x = 0; x < turned.getWidth(); x++) {
                    grid.append((char) ('a' - 1 + (turned.getRGB(x, y) & 0xFF)));
                }
            }
            assertThat(grid.toString()).as("orientation %d", orientation).isEqualTo(expected[orientation]);
        }
    }

    @Test
    @DisplayName("a large photo is scaled down to 1200 px on its longest side")
    void scalesDown() {
        BufferedImage image = TestImages.read(ImagePreparer.prepare(
                TestImages.jpeg(3000, 2000), ImagePreparer.Use.PHOTO, "photo").content());

        assertThat(image.getWidth()).isEqualTo(1200);
        assertThat(image.getHeight()).isEqualTo(800);
    }

    @Test
    @DisplayName("a logo stays a PNG and keeps its transparency")
    void logoKeepsTransparency() {
        ImagePreparer.Prepared logo = ImagePreparer.prepare(TestImages.png(64, 32), ImagePreparer.Use.LOGO, "logo");

        assertThat(logo.type()).isEqualTo(ImageType.PNG);
        BufferedImage image = TestImages.read(logo.content());
        assertThat(image.getColorModel().hasAlpha()).isTrue();
        assertThat(image.getRGB(0, 0) >>> 24).isZero();
        assertThat(reddish(image.getRGB(10, 10))).isTrue();
    }

    @Test
    @DisplayName("a WebP is read and saved as a JPEG")
    void webp() {
        byte[] webp = Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==");

        ImagePreparer.Prepared photo = ImagePreparer.prepare(webp, ImagePreparer.Use.PHOTO, "photo");

        assertThat(photo.type()).isEqualTo(ImageType.JPEG);
        assertThat(TestImages.read(photo.content()).getWidth()).isEqualTo(1);
    }

    @Test
    @DisplayName("a small file claiming enormous dimensions is refused before it is opened")
    void refusesHugeDimensions() {
        assertThatThrownBy(() -> ImagePreparer.prepare(TestImages.pngHeaderOnly(10_000, 10_000),
                ImagePreparer.Use.PHOTO, "photo"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("too large in pixels");
    }

    @Test
    @DisplayName("a file that only looks like an image is refused with a plain message")
    void refusesUnreadable() {
        byte[] fake = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 9, 9, 9};

        assertThatThrownBy(() -> ImagePreparer.prepare(fake, ImagePreparer.Use.PHOTO, "photo"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("could not be read");
    }

    @Test
    @DisplayName("a damaged EXIF block is read as 'as it is', never an error")
    void malformedExif() {
        byte[] broken = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0, 40, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M'};
        assertThat(JpegOrientation.read(broken)).isEqualTo(1);
        assertThat(JpegOrientation.read(TestImages.jpegWithExif(8, 8, 8))).isEqualTo(8);
        assertThat(JpegOrientation.read(TestImages.png(8, 8))).isEqualTo(1);
    }
}

package com.schoolmanagement.common.pdf;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The space a logo gets on a letterhead or card: square, or wider for a wide logo. */
@DisplayName("Logo space")
class PdfLetterheadLogoTest {

    @Test
    @DisplayName("a square or tall logo keeps a square space")
    void squareOrTall() {
        assertThat(PdfLetterhead.wideLogoWidth(56, 600, 600)).isEqualTo(56f);
        assertThat(PdfLetterhead.wideLogoWidth(56, 400, 800)).isEqualTo(56f);
    }

    @Test
    @DisplayName("a wide logo gets a wider space, up to 2.5 times its height")
    void wide() {
        assertThat(PdfLetterhead.wideLogoWidth(56, 800, 400)).isEqualTo(112f);
        assertThat(PdfLetterhead.wideLogoWidth(56, 1200, 300)).isEqualTo(140f);
    }

    @Test
    @DisplayName("an image with no size falls back to a square")
    void noSize() {
        assertThat(PdfLetterhead.wideLogoWidth(56, 0, 0)).isEqualTo(56f);
    }
}

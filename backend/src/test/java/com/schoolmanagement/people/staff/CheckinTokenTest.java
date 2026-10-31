package com.schoolmanagement.people.staff;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What a staff card's QR code holds, and what a scan of it gives back. */
@DisplayName("Staff card code")
class CheckinTokenTest {

    private static final String CODE = "3f9a1c7e5b2d4a6f8e0c1b3d5f7a9c2e";

    @Test
    @DisplayName("the new card's code: a link to the verify page, in capitals; a site under a folder keeps the folder")
    void link() {
        assertThat(CheckinToken.verifyLink("https://app.schoolsoft.in", CODE))
                .isEqualTo("HTTPS://APP.SCHOOLSOFT.IN/V/3F9A1C7E5B2D4A6F8E0C1B3D5F7A9C2E");
        assertThat(CheckinToken.verifyLink("http://localhost:5173/", CODE))
                .isEqualTo("HTTP://LOCALHOST:5173/V/3F9A1C7E5B2D4A6F8E0C1B3D5F7A9C2E");
        assertThat(CheckinToken.verifyLink("https://example.in/school", CODE))
                .isEqualTo("HTTPS://EXAMPLE.IN/school/V/3F9A1C7E5B2D4A6F8E0C1B3D5F7A9C2E");
    }

    @Test
    @DisplayName("a scan of the new card, in capitals or not, from any site, gives the code; the old card is marked as old")
    void read() {
        for (String scanned : new String[]{
                "HTTPS://APP.SCHOOLSOFT.IN/V/3F9A1C7E5B2D4A6F8E0C1B3D5F7A9C2E",
                "https://app.schoolsoft.in/v/3f9a1c7e5b2d4a6f8e0c1b3d5f7a9c2e",
                "http://localhost:5173/v/3f9a1c7e5b2d4a6f8e0c1b3d5f7a9c2e/",
                "https://example.in/school/V/3F9A1C7E5B2D4A6F8E0C1B3D5F7A9C2E"}) {
            assertThat(CheckinToken.read(scanned)).as(scanned).contains(new CheckinToken.Scanned(CODE, false));
        }
        assertThat(CheckinToken.read("SMSTAFF1:" + CODE)).contains(new CheckinToken.Scanned(CODE, true));
        assertThat(CheckinToken.read(CODE)).contains(new CheckinToken.Scanned(CODE, false));
        // The code on its own in capitals, as the card's link carries it to the verify page.
        assertThat(CheckinToken.read(CODE.toUpperCase())).contains(new CheckinToken.Scanned(CODE, false));
    }

    @Test
    @DisplayName("anything else is not one of our cards")
    void notOurs() {
        for (String scanned : new String[]{null, "", "upi://pay?pa=shop@upi", "https://shop.in/v/123",
                "https://shop.in/v/" + CODE + "/more", "ftp://x.in/v/" + CODE, "SMSTAFF1:not-hex",
                "SMSTAFF1:" + CODE.toUpperCase()}) {
            assertThat(CheckinToken.read(scanned)).as(String.valueOf(scanned)).isEmpty();
        }
    }
}

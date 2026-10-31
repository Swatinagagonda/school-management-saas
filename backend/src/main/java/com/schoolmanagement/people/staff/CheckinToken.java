package com.schoolmanagement.people.staff;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What the QR code on a staff ID card carries.
 *
 * <p>128 random bits from {@link SecureRandom}, as 32 hex characters -- never
 * the employee number or a database id, so a card cannot be forged from
 * someone's details or guessed by counting.
 *
 * <p>Two printed forms carry the same code. The new ID card (2026-10-31) holds
 * a link to the verify page, {@code <site>/v/<code>}, so any phone camera opens
 * it. The old printed check-in card holds {@code SMSTAFF1:<code>}; it keeps
 * checking in until the school switches old cards off. Either way a scanner
 * pointed at a parcel label or a payment QR rejects it on the phone.
 *
 * <p>The code is a credential: it is never written to a log or put in an
 * error message.
 */
public final class CheckinToken {

    /** Written before the token in the old printed check-in card's QR code. */
    public static final String PREFIX = "SMSTAFF1:";

    /** The verify page's path before the code, in the new card's link. */
    public static final String VERIFY_PATH = "/V/";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN = Pattern.compile("[0-9a-f]{32}");
    /**
     * Any site, as the address may change before cards are printed: the code is what counts.
     * In capitals or not -- the card prints the link in capitals (see {@link #verifyLink}).
     */
    private static final Pattern LINK = Pattern.compile("(?i)https?://[^/\\s]+(?:/[^\\s]*)?/v/([0-9a-f]{32})/?");

    /** A scanned card: its code, and whether it is an old printed check-in card. */
    public record Scanned(String token, boolean oldCard) {
    }

    private CheckinToken() {
    }

    public static String generate() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /**
     * The new ID card's QR code: a link to the verify page on this site, in
     * capitals. A QR code holds capitals and digits in far fewer squares than
     * small letters, so on a card's small corner each square is bigger and
     * reads more easily. Web addresses ignore capitals in the site's name, the
     * app's pages ignore them in the path, and the code is read either way. A
     * site under a folder keeps the folder as written, as servers may not.
     */
    public static String verifyLink(String siteAddress, String token) {
        String site = siteAddress.endsWith("/") ? siteAddress.substring(0, siteAddress.length() - 1) : siteAddress;
        int path = site.indexOf('/', site.indexOf("://") + 3);
        String upper = path < 0 ? site.toUpperCase(Locale.ROOT)
                : site.substring(0, path).toUpperCase(Locale.ROOT) + site.substring(path);
        return upper + VERIFY_PATH + token.toUpperCase(Locale.ROOT);
    }

    /**
     * The token inside a scanned code, or empty for anything that is not one
     * of our cards. Only the exact shape is accepted, so nothing a scanner
     * reads is ever used in a query unchecked.
     */
    public static Optional<String> fromScan(String scanned) {
        return read(scanned).map(Scanned::token);
    }

    /** The same, saying which kind of card it was. */
    public static Optional<Scanned> read(String scanned) {
        if (scanned == null) {
            return Optional.empty();
        }
        String text = scanned.trim();
        var link = LINK.matcher(text);
        if (link.matches()) {
            return Optional.of(new Scanned(link.group(1).toLowerCase(Locale.ROOT), false));
        }
        boolean old = text.startsWith(PREFIX);
        if (old) {
            text = text.substring(PREFIX.length());
        } else {
            // The code on its own, as the verify page sends it from the card's link: capitals or not.
            text = text.toLowerCase(Locale.ROOT);
        }
        return TOKEN.matcher(text).matches() ? Optional.of(new Scanned(text, old)) : Optional.empty();
    }
}

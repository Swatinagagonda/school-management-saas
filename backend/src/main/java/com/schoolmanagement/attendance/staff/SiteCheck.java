package com.schoolmanagement.attendance.staff;

import java.math.BigInteger;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Is the scanning phone at school?
 *
 * <p>Two checks a school can switch on, either of which is enough:
 * <ul>
 *   <li><b>Network</b> -- the address the request arrives from is one of the
 *       school's. A web page cannot read the Wi-Fi name, so the public
 *       address the school's connection presents is what is compared.</li>
 *   <li><b>Location</b> -- the phone's GPS position is within the radius of
 *       the school. Allowance is made for GPS error, up to 100 m.</li>
 * </ul>
 *
 * <p>This stops a photo of a card being scanned from somewhere else. It does
 * not stop a colleague bringing someone's card to the gate: that is what the
 * photo shown on every scan is for.
 *
 * <p>Pure, so every case can be tested without a phone or a network.
 */
public final class SiteCheck {

    /** GPS reports how unsure it is; beyond this, the reading is not trusted to help. */
    static final double MAX_ACCURACY_ALLOWANCE_M = 100;

    private static final double EARTH_RADIUS_M = 6_371_000;

    private static final Pattern IPV4 = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    /** Hex, colons and (for the ::ffff:1.2.3.4 form) dots: no host name can look like this. */
    private static final Pattern IPV6 = Pattern.compile("[0-9a-fA-F:.]*:[0-9a-fA-F:.]*");

    private SiteCheck() {
    }

    /** @param reason why a scan was refused; null when allowed */
    public record Result(boolean allowed, String reason) {
        static final Result OK = new Result(true, null);
    }

    /** Where the phone says it is, if it said. */
    public record Position(double latitude, double longitude, Double accuracyMeters) {
    }

    public static Result check(StaffCheckinSettings settings, String clientAddress, Position position) {
        boolean location = settings.isRequireLocation();
        boolean network = settings.isRequireNetwork();
        if (!location && !network) {
            return Result.OK;
        }
        if (network && onNetwork(settings.getAllowedNetworks(), clientAddress)) {
            return Result.OK;
        }
        if (location) {
            if (position == null) {
                return new Result(false, network
                        ? "This phone is not on the school's network, and its location is not available. "
                                + "Allow location access, or connect to the school Wi-Fi."
                        : "This phone's location is not available. Allow location access and try again.");
            }
            double distance = distanceMeters(settings.getLatitude().doubleValue(),
                    settings.getLongitude().doubleValue(), position.latitude(), position.longitude());
            double allowance = position.accuracyMeters() == null
                    ? 0
                    : Math.min(Math.max(position.accuracyMeters(), 0), MAX_ACCURACY_ALLOWANCE_M);
            if (distance - allowance <= settings.getRadiusMeters()) {
                return Result.OK;
            }
            return new Result(false, "This phone is about %d m from school. Scans only count at school."
                    .formatted(Math.round(distance)));
        }
        return new Result(false, "This phone is not on the school's network. Connect to the school Wi-Fi.");
    }

    /** Great-circle distance, in metres. */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Whether an address is inside any of the school's networks. */
    public static boolean onNetwork(String allowedNetworks, String address) {
        Optional<byte[]> client = literal(address);
        if (client.isEmpty() || allowedNetworks == null) {
            return false;
        }
        for (String network : split(allowedNetworks)) {
            try {
                if (contains(network, client.get())) {
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
                // Settings are validated on save; a bad entry simply matches nothing.
            }
        }
        return false;
    }

    /**
     * Checks a comma-separated list typed into settings and returns it tidied:
     * "103.21.4.7, 49.36.0.0/16". Throws with a message a person can act on.
     */
    public static String normalise(String allowedNetworks) {
        List<String> tidy = new ArrayList<>();
        for (String network : split(allowedNetworks)) {
            parseNetwork(network);
            tidy.add(network);
        }
        return String.join(", ", tidy);
    }

    private static List<String> split(String csv) {
        List<String> parts = new ArrayList<>();
        if (csv == null) {
            return parts;
        }
        for (String part : csv.split("[,\\s]+")) {
            if (!part.isBlank()) {
                parts.add(part.trim());
            }
        }
        return parts;
    }

    private static boolean contains(String network, byte[] client) {
        Network parsed = parseNetwork(network);
        if (parsed.address().length != client.length) {
            return false;
        }
        int bits = parsed.address().length * 8;
        BigInteger mask = parsed.prefix() == 0
                ? BigInteger.ZERO
                : BigInteger.ONE.shiftLeft(bits).subtract(BigInteger.ONE)
                        .xor(BigInteger.ONE.shiftLeft(bits - parsed.prefix()).subtract(BigInteger.ONE));
        return new BigInteger(1, parsed.address()).and(mask).equals(new BigInteger(1, client).and(mask));
    }

    private record Network(byte[] address, int prefix) {
    }

    private static Network parseNetwork(String network) {
        String[] parts = network.split("/", 2);
        byte[] address = literal(parts[0]).orElseThrow(() -> new IllegalArgumentException(
                "\"%s\" is not an internet address. Use one like 103.21.4.7 or 49.36.0.0/16.".formatted(network)));
        int max = address.length * 8;
        int prefix = max;
        if (parts.length == 2) {
            try {
                prefix = Integer.parseInt(parts[1]);
            } catch (NumberFormatException exception) {
                prefix = -1;
            }
            if (prefix < 8 || prefix > max) {
                throw new IllegalArgumentException(
                        "\"%s\": the part after / must be between 8 and %d.".formatted(network, max));
            }
        }
        return new Network(address, prefix);
    }

    /**
     * The bytes of an IP literal, or empty. Only strings shaped like an
     * address reach {@link InetAddress}, so this can never trigger a DNS
     * lookup of a name someone typed.
     */
    private static Optional<byte[]> literal(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String candidate = text.trim();
        boolean v4 = IPV4.matcher(candidate).matches();
        boolean v6 = !v4 && IPV6.matcher(candidate).matches();
        if (!v4 && !v6) {
            return Optional.empty();
        }
        if (v4) {
            for (String octet : candidate.split("\\.")) {
                if (Integer.parseInt(octet) > 255) {
                    return Optional.empty();
                }
            }
        }
        try {
            byte[] bytes = InetAddress.getByName(candidate).getAddress();
            // Java hands back an IPv4-mapped IPv6 address (::ffff:1.2.3.4) as
            // the IPv4 address it wraps, so the two forms compare alike.
            return Optional.of(bytes);
        } catch (UnknownHostException exception) {
            return Optional.empty();
        }
    }
}

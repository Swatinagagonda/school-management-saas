package com.schoolmanagement.attendance.staff;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Is the scanning phone at school?")
class SiteCheckTest {

    /** Mysuru Palace, give or take. */
    private static final double LAT = 12.305200;
    private static final double LON = 76.655100;

    private static StaffCheckinSettings location(int radius) {
        StaffCheckinSettings s = new StaffCheckinSettings();
        s.setRequireLocation(true);
        s.setLatitude(new BigDecimal("12.305200"));
        s.setLongitude(new BigDecimal("76.655100"));
        s.setRadiusMeters(radius);
        return s;
    }

    private static StaffCheckinSettings network(String networks) {
        StaffCheckinSettings s = new StaffCheckinSettings();
        s.setRequireNetwork(true);
        s.setAllowedNetworks(networks);
        return s;
    }

    @Test
    @DisplayName("with no check switched on, every scan is allowed")
    void noChecks() {
        assertThat(SiteCheck.check(new StaffCheckinSettings(), "8.8.8.8", null).allowed()).isTrue();
    }

    @Test
    @DisplayName("a phone inside the radius passes; one across town is refused with the distance")
    void location() {
        // About 111 m north.
        assertThat(SiteCheck.check(location(200), null,
                new SiteCheck.Position(LAT + 0.001, LON, 10.0)).allowed()).isTrue();

        SiteCheck.Result far = SiteCheck.check(location(200), null, new SiteCheck.Position(12.3500, 76.6551, 10.0));
        assertThat(far.allowed()).isFalse();
        assertThat(far.reason()).contains("m from school");
    }

    @Test
    @DisplayName("GPS error is allowed for, but only up to 100 m")
    void accuracy() {
        // About 278 m away: outside 200 m, inside 200 m plus 80 m of GPS error.
        SiteCheck.Position fuzzy = new SiteCheck.Position(LAT + 0.0025, LON, 80.0);
        assertThat(SiteCheck.check(location(200), null, fuzzy).allowed()).isTrue();

        // A reading claiming 5 km of error does not let a phone 1 km away through.
        SiteCheck.Position vague = new SiteCheck.Position(LAT + 0.009, LON, 5000.0);
        assertThat(SiteCheck.check(location(200), null, vague).allowed()).isFalse();
    }

    @Test
    @DisplayName("a location check with no location from the phone is refused, and says why")
    void noPosition() {
        SiteCheck.Result result = SiteCheck.check(location(200), "8.8.8.8", null);
        assertThat(result.allowed()).isFalse();
        assertThat(result.reason()).contains("Allow location access");
    }

    @Test
    @DisplayName("a network check matches single addresses and ranges, IPv4 and IPv6")
    void networks() {
        String allowed = "103.21.4.7, 49.36.0.0/16, 2401:4900::/32";
        assertThat(SiteCheck.onNetwork(allowed, "103.21.4.7")).isTrue();
        assertThat(SiteCheck.onNetwork(allowed, "103.21.4.8")).isFalse();
        assertThat(SiteCheck.onNetwork(allowed, "49.36.200.1")).isTrue();
        assertThat(SiteCheck.onNetwork(allowed, "49.37.0.1")).isFalse();
        assertThat(SiteCheck.onNetwork(allowed, "2401:4900:1c2a::5")).isTrue();
        assertThat(SiteCheck.onNetwork(allowed, "2402:4900::5")).isFalse();
        // The IPv4-mapped form a dual-stack server may report.
        assertThat(SiteCheck.onNetwork(allowed, "::ffff:103.21.4.7")).isTrue();
        assertThat(SiteCheck.onNetwork(allowed, null)).isFalse();
    }

    @Test
    @DisplayName("either check is enough when both are on")
    void eitherCheck() {
        StaffCheckinSettings both = location(200);
        both.setRequireNetwork(true);
        both.setAllowedNetworks("103.21.4.7");

        // On the school network, with no location at all.
        assertThat(SiteCheck.check(both, "103.21.4.7", null).allowed()).isTrue();
        // On mobile data, standing at the gate.
        assertThat(SiteCheck.check(both, "8.8.8.8", new SiteCheck.Position(LAT, LON, 15.0)).allowed()).isTrue();
        // Neither.
        assertThat(SiteCheck.check(both, "8.8.8.8", null).allowed()).isFalse();
    }

    @Test
    @DisplayName("network settings are tidied, and a name or a bad range is refused rather than looked up")
    void normalise() {
        assertThat(SiteCheck.normalise(" 103.21.4.7,49.36.0.0/16 ")).isEqualTo("103.21.4.7, 49.36.0.0/16");
        assertThat(SiteCheck.normalise("")).isEmpty();
        assertThatThrownBy(() -> SiteCheck.normalise("school.example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not an internet address");
        assertThatThrownBy(() -> SiteCheck.normalise("cafe"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SiteCheck.normalise("300.1.1.1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SiteCheck.normalise("49.36.0.0/4"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("between 8 and 32");
        // A network setting that nobody could match does not crash the check.
        assertThat(SiteCheck.onNetwork("not-an-address", "8.8.8.8")).isFalse();
    }

    @Test
    @DisplayName("distance is great-circle metres")
    void distance() {
        assertThat(SiteCheck.distanceMeters(LAT, LON, LAT, LON)).isZero();
        assertThat(SiteCheck.distanceMeters(LAT, LON, LAT + 0.001, LON)).isBetween(110.0, 112.0);
    }
}

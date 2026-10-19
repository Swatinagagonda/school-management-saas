package com.schoolmanagement.platform.school;

import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * "Today" as the school sees it.
 *
 * <p>The server runs in UTC. A school in India is 5 1/2 hours ahead, so
 * between midnight and 05:30 IST {@code LocalDate.now()} on the server is
 * still yesterday -- a payment taken at 00:30 would be refused as "in the
 * future" the other way round, and a late fee would start a day late. Every
 * date that means "today at this school" comes from here instead.
 */
@Component
public class SchoolClock {

    private static final Logger log = LoggerFactory.getLogger(SchoolClock.class);

    /** What a school with a missing or unreadable timezone is assumed to use. */
    static final ZoneId FALLBACK_ZONE = ZoneId.of("Asia/Kolkata");

    private final SchoolRepository schools;
    private final Clock clock;

    // The constructor Spring uses: with two, it cannot tell which to call.
    @org.springframework.beans.factory.annotation.Autowired
    public SchoolClock(SchoolRepository schools) {
        this(schools, Clock.systemUTC());
    }

    /** For tests that need to stand on a particular day. */
    public SchoolClock(SchoolRepository schools, Clock clock) {
        this.schools = schools;
        this.clock = clock;
    }

    /** Today at the current tenant's school. */
    public LocalDate today() {
        return today(TenantContext.require());
    }

    public LocalDate today(Long schoolId) {
        ZoneId zone = schools.findById(schoolId).map(SchoolClock::zoneOf).orElse(FALLBACK_ZONE);
        return LocalDate.now(clock.withZone(zone));
    }

    /** The current tenant's timezone: for "late after 09:15" and the like. */
    public ZoneId zone() {
        return schools.findById(TenantContext.require()).map(SchoolClock::zoneOf).orElse(FALLBACK_ZONE);
    }

    /** The instant now; with {@link #zone()} it gives the time on the school's clocks. */
    public java.time.Instant now() {
        return clock.instant();
    }

    public LocalDate today(School school) {
        return LocalDate.now(clock.withZone(zoneOf(school)));
    }

    static ZoneId zoneOf(School school) {
        String timezone = school.getTimezone();
        if (timezone == null || timezone.isBlank()) {
            return FALLBACK_ZONE;
        }
        try {
            return ZoneId.of(timezone);
        } catch (DateTimeException exception) {
            log.warn("School {} has an unreadable timezone '{}'; using {}",
                    school.getId(), timezone, FALLBACK_ZONE);
            return FALLBACK_ZONE;
        }
    }
}

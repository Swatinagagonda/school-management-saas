package com.schoolmanagement.transport;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Bus tracking, step T2 (owner, 2026-12-24): two jobs, school by school, every school included (read-only ones too:
 * keeping data no longer needed is not the school's choice). Counts are logged, never names or places.
 * <ul>
 *   <li>Every 15 minutes: a trip with no location for 3 hours ends by itself (the phone was switched off).</li>
 *   <li>Nightly: location points older than 30 days are deleted; trips older than 90 days are deleted, with their
 *       boarding ticks and any points left.</li>
 * </ul>
 */
@Component
public class TransportJobs {

    private static final Logger log = LoggerFactory.getLogger(TransportJobs.class);

    public static final int KEEP_POINTS_DAYS = 30;
    public static final int KEEP_TRIPS_DAYS = 90;

    private final SchoolRepository schools;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public TransportJobs(SchoolRepository schools, JdbcTemplate jdbc, TransactionTemplate tx) {
        this.schools = schools;
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @Scheduled(cron = "${app.transport.silent-trip-cron:0 */15 * * * *}", zone = "Asia/Kolkata")
    public void endSilentTrips() {
        int total = 0;
        for (School school : schools.findAll()) {
            try {
                total += endSilentTrips(school.getId(), Instant.now());
            } catch (RuntimeException failure) {
                log.error("Transport: ending silent trips failed for school {}; tried again soon", school.getId(), failure);
            }
        }
        if (total > 0) {
            log.info("Transport: ended {} trip(s) with no location for 3 hours", total);
        }
    }

    /** One school: trips with no point (or, with none at all, no start) for 3 hours end as NO_SIGNAL. */
    public int endSilentTrips(Long schoolId, Instant now) {
        Timestamp since = Timestamp.from(DriveService.silentSince(now));
        Timestamp at = Timestamp.from(now);
        Integer n = TenantContext.runAs(schoolId, () -> tx.execute(s -> jdbc.update("""
                UPDATE transport_trips SET ended_at = GREATEST(COALESCE(last_seen_at, started_at), started_at),
                                           end_reason = 'NO_SIGNAL', updated_at = ?
                 WHERE ended_at IS NULL AND COALESCE(last_seen_at, started_at) < ?""", at, since)));
        return n == null ? 0 : n;
    }

    @Scheduled(cron = "${app.transport.retention-cron:0 50 2 * * *}", zone = "Asia/Kolkata")
    public void nightly() {
        int points = 0;
        int trips = 0;
        for (School school : schools.findAll()) {
            try {
                int[] removed = removeOld(school.getId(), Instant.now(), false);
                points += removed[0];
                trips += removed[1];
            } catch (RuntimeException failure) {
                log.error("Transport retention failed for school {}; tried again tomorrow", school.getId(), failure);
            }
        }
        log.info("Transport retention: removed {} location point(s) and {} trip(s) in all", points, trips);
    }

    /** One school: {points, trips} removed (or, with dryRun, that would be). */
    public int[] removeOld(Long schoolId, Instant now, boolean dryRun) {
        Timestamp pointsBefore = Timestamp.from(now.minus(KEEP_POINTS_DAYS, ChronoUnit.DAYS));
        Timestamp tripsBefore = Timestamp.from(now.minus(KEEP_TRIPS_DAYS, ChronoUnit.DAYS));
        int[] removed = TenantContext.runAs(schoolId, () -> tx.execute(s -> {
            if (dryRun) {
                Integer p = jdbc.queryForObject("SELECT COUNT(*) FROM transport_locations WHERE recorded_at < ?", Integer.class, pointsBefore);
                Integer t = jdbc.queryForObject("SELECT COUNT(*) FROM transport_trips WHERE started_at < ? AND ended_at IS NOT NULL",
                        Integer.class, tripsBefore);
                return new int[] {p == null ? 0 : p, t == null ? 0 : t};
            }
            int p = jdbc.update("DELETE FROM transport_locations WHERE recorded_at < ?", pointsBefore);
            int t = jdbc.update("DELETE FROM transport_trips WHERE started_at < ? AND ended_at IS NOT NULL", tripsBefore);
            return new int[] {p, t};
        }));
        if (removed[0] + removed[1] > 0) {
            log.info("Transport retention: school {}: {} {} point(s) and {} trip(s)", schoolId,
                    dryRun ? "would remove" : "removed", removed[0], removed[1]);
        }
        return removed;
    }
}

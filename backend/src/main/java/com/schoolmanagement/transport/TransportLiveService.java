package com.schoolmanagement.transport;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.school.SchoolClock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bus tracking, step T5 (owner, 2026-12-24): the office's and principal's view. Every running bus on one map with
 * warnings shown on the screen only (late, not moving, no signal; nobody is sent anything); the trips of the last 90
 * days with the stops reached and the children ticked; and a replay of a trip's path for 30 days, while its points
 * are kept. Behind transport:manage; the school wall and the campus limit (through the bus) apply.
 */
@Service
public class TransportLiveService {

    /** Late: the next stop's planned time passed this long ago and the bus has not reached it. */
    public static final Duration LATE_AFTER = Duration.ofMinutes(10);
    /** Not moving: the bus stayed within this many metres for this long. */
    public static final int STILL_M = 50;
    public static final Duration STILL_FOR = Duration.ofMinutes(10);
    /** No signal: no location for this long. */
    public static final Duration SILENT_FOR = Duration.ofMinutes(5);
    public static final int MAX_TRIPS = 500;

    public record Warnings(Integer lateMinutes, boolean notMoving, boolean noSignal) {
    }

    public record LiveBus(UUID tripId, String busNumber, String routeName, DriveService.Direction direction,
                          String driverName, Instant startedAt, Instant lastSeenAt, BigDecimal latitude,
                          BigDecimal longitude, String nextStop, int boarded, int children, Warnings warnings) {
    }

    public record TripRow(UUID tripId, LocalDate day, String busNumber, String routeName, DriveService.Direction direction,
                          String driverName, Instant startedAt, Instant endedAt, String endReason, int boarded,
                          int dropped, int children) {
    }

    public record StopReached(String name, LocalTime planned, Instant reachedAt) {
    }

    public record ChildTick(String name, String stopName, Instant boardedAt, Instant droppedAt) {
    }

    public record PathPoint(BigDecimal latitude, BigDecimal longitude, Instant at) {
    }

    public record TripDetail(TripRow trip, List<StopReached> stops, List<ChildTick> children, boolean replayKept,
                             List<PathPoint> path) {
    }

    private record Trip(long id, UUID uuid, long routeId, DriveService.Direction direction, Instant startedAt,
                        Instant endedAt, String endReason, Instant lastSeenAt, BigDecimal lat, BigDecimal lng,
                        String busNumber, String routeName, String driverName) {
    }

    private final JdbcTemplate jdbc;
    private final SchoolClock clock;
    private final TransportRouteRepository routeRecords;
    private final RouteStopRepository stopRecords;

    public TransportLiveService(JdbcTemplate jdbc, SchoolClock clock, TransportRouteRepository routeRecords,
                                RouteStopRepository stopRecords) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.routeRecords = routeRecords;
        this.stopRecords = stopRecords;
    }

    // =====================================================================

    /** Every running bus, with its warnings. */
    @Transactional(readOnly = true)
    public List<LiveBus> live() {
        Instant now = clock.now();
        List<LiveBus> out = new ArrayList<>();
        for (Trip t : trips("t.ended_at IS NULL", List.of())) {
            List<StopTimes> stops = stops(t);
            List<double[]> points = points(t.id());
            Map<Integer, Instant> reached = reached(stops, points);
            int[] counts = counts(t);
            String next = null;
            Integer late = null;
            for (int i = 0; i < stops.size(); i++) {
                if (reached.containsKey(i)) {
                    continue;
                }
                next = stops.get(i).name();
                LocalTime planned = stops.get(i).planned();
                if (planned != null) {
                    Instant due = clock.today().atTime(planned).atZone(clock.zone()).toInstant();
                    long minutes = Duration.between(due, now).toMinutes();
                    if (Duration.between(due, now).compareTo(LATE_AFTER) > 0) {
                        late = (int) minutes;
                    }
                }
                break;
            }
            boolean noSignal = t.lastSeenAt() == null
                    ? Duration.between(t.startedAt(), now).compareTo(SILENT_FOR) > 0
                    : Duration.between(t.lastSeenAt(), now).compareTo(SILENT_FOR) > 0;
            out.add(new LiveBus(t.uuid(), t.busNumber(), t.routeName(), t.direction(), t.driverName(), t.startedAt(),
                    t.lastSeenAt(), t.lat(), t.lng(), next, counts[0], counts[2],
                    new Warnings(late, !noSignal && still(points, now), noSignal)));
        }
        return out;
    }

    /** The trips that started between two days (the school's days), newest first; a bus or a route if given. */
    @Transactional(readOnly = true)
    public List<TripRow> trips(LocalDate from, LocalDate to, UUID busId, UUID routeId) {
        LocalDate today = clock.today();
        LocalDate first = from == null ? today.minusDays(TransportJobs.KEEP_TRIPS_DAYS) : from;
        LocalDate last = to == null ? today : to;
        ZoneId zone = clock.zone();
        List<Object> args = new ArrayList<>(List.of(Timestamp.from(first.atStartOfDay(zone).toInstant()),
                Timestamp.from(last.plusDays(1).atStartOfDay(zone).toInstant())));
        StringBuilder where = new StringBuilder("t.started_at >= ? AND t.started_at < ?");
        if (busId != null) {
            where.append(" AND b.uuid = ?");
            args.add(busId);
        }
        if (routeId != null) {
            where.append(" AND r.uuid = ?");
            args.add(routeId);
        }
        return trips(where.toString(), args).stream().limit(MAX_TRIPS).map(this::row).toList();
    }

    @Transactional(readOnly = true)
    public TripDetail trip(UUID tripId) {
        Trip t = trips("t.uuid = ?", List.of(tripId)).stream().findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Trip", tripId));
        List<StopTimes> stops = stops(t);
        List<double[]> points = points(t.id());
        Map<Integer, Instant> reached = reached(stops, points);
        List<StopReached> stopList = new ArrayList<>();
        for (int i = 0; i < stops.size(); i++) {
            stopList.add(new StopReached(stops.get(i).name(), stops.get(i).planned(), reached.get(i)));
        }
        List<ChildTick> children = jdbc.query("""
                SELECT st.first_name || ' ' || st.last_name AS name, sp.name AS stop_name, b.boarded_at, b.dropped_at
                  FROM student_transport x
                  JOIN students st ON st.id = x.student_id
                  JOIN transport_stops sp ON sp.id = x.stop_id
                  LEFT JOIN transport_boarding b ON b.student_id = st.id AND b.trip_id = ?
                 WHERE x.route_id = ?
                UNION
                SELECT st.first_name || ' ' || st.last_name, NULL, b.boarded_at, b.dropped_at
                  FROM transport_boarding b JOIN students st ON st.id = b.student_id
                 WHERE b.trip_id = ? AND NOT EXISTS (SELECT 1 FROM student_transport x WHERE x.student_id = b.student_id AND x.route_id = ?)
                 ORDER BY 2 NULLS LAST, 1""",
                (rs, n) -> new ChildTick(rs.getString(1), rs.getString(2), instant(rs.getTimestamp(3)), instant(rs.getTimestamp(4))),
                t.id(), t.routeId(), t.id(), t.routeId());
        List<PathPoint> path = new ArrayList<>();
        for (double[] p : points) {
            path.add(new PathPoint(BigDecimal.valueOf(p[0]), BigDecimal.valueOf(p[1]), Instant.ofEpochMilli((long) p[2])));
        }
        return new TripDetail(row(t), stopList, children, !path.isEmpty(), path);
    }

    // =====================================================================

    private List<Trip> trips(String where, List<Object> args) {
        return jdbc.query("""
                SELECT t.id, t.uuid, t.route_id, t.direction, t.started_at, t.ended_at, t.end_reason, t.last_seen_at,
                       t.last_latitude, t.last_longitude, b.bus_number, r.name AS route_name,
                       s.first_name || ' ' || s.last_name AS driver_name
                  FROM transport_trips t
                  JOIN transport_buses b ON b.id = t.bus_id
                  JOIN transport_routes r ON r.id = t.route_id
                  JOIN staff s ON s.id = t.driver_id
                 WHERE\s""" + where + " ORDER BY t.started_at DESC",
                (rs, n) -> new Trip(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getLong("route_id"),
                        DriveService.Direction.valueOf(rs.getString("direction")), instant(rs.getTimestamp("started_at")),
                        instant(rs.getTimestamp("ended_at")), rs.getString("end_reason"),
                        instant(rs.getTimestamp("last_seen_at")), rs.getBigDecimal("last_latitude"),
                        rs.getBigDecimal("last_longitude"), rs.getString("bus_number"), rs.getString("route_name"),
                        rs.getString("driver_name")),
                args.toArray());
    }

    private TripRow row(Trip t) {
        int[] counts = counts(t);
        return new TripRow(t.uuid(), t.startedAt().atZone(clock.zone()).toLocalDate(), t.busNumber(), t.routeName(),
                t.direction(), t.driverName(), t.startedAt(), t.endedAt(), t.endReason(), counts[0], counts[1], counts[2]);
    }

    /** {boarded, dropped, children on the route}. */
    private int[] counts(Trip t) {
        return jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM transport_boarding WHERE trip_id = ? AND boarded_at IS NOT NULL),
                       (SELECT COUNT(*) FROM transport_boarding WHERE trip_id = ? AND dropped_at IS NOT NULL),
                       (SELECT COUNT(*) FROM student_transport WHERE route_id = ?)""",
                (rs, n) -> new int[] {rs.getInt(1), rs.getInt(2), rs.getInt(3)}, t.id(), t.id(), t.routeId());
    }

    private record StopTimes(String name, double lat, double lng, LocalTime planned) {
    }

    /** The route's stops in the order this trip reaches them, with their planned times (read through the records). */
    private List<StopTimes> stops(Trip t) {
        TransportRoute route = routeRecords.findById(t.routeId()).orElseThrow();
        List<StopTimes> stops = new ArrayList<>();
        for (RouteStop s : stopRecords.findByRouteOrderByPositionAsc(route)) {
            stops.add(new StopTimes(s.getName(), s.getLatitude().doubleValue(), s.getLongitude().doubleValue(),
                    t.direction() == DriveService.Direction.MORNING ? s.getMorningTime() : s.getEveningTime()));
        }
        if (t.direction() == DriveService.Direction.EVENING) {
            Collections.reverse(stops);
        }
        return stops;
    }

    /** {latitude, longitude, epoch millis}, oldest first. */
    private List<double[]> points(long tripId) {
        return jdbc.query("SELECT latitude, longitude, recorded_at FROM transport_locations WHERE trip_id = ? ORDER BY recorded_at",
                (rs, n) -> new double[] {rs.getDouble(1), rs.getDouble(2), rs.getTimestamp(3).getTime()}, tripId);
    }

    /** For each stop index, the first time the bus came within the stop's distance. */
    private static Map<Integer, Instant> reached(List<StopTimes> stops, List<double[]> points) {
        Map<Integer, Instant> reached = new HashMap<>();
        for (int i = 0; i < stops.size(); i++) {
            for (double[] p : points) {
                if (DriveService.metres(p[0], p[1], stops.get(i).lat(), stops.get(i).lng()) <= DriveService.AT_STOP_M) {
                    reached.put(i, Instant.ofEpochMilli((long) p[2]));
                    break;
                }
            }
        }
        return reached;
    }

    /** The bus has been within STILL_M of where it is now for the last STILL_FOR (and has points that far back). */
    static boolean still(List<double[]> points, Instant now) {
        if (points.isEmpty()) {
            return false;
        }
        long since = now.minus(STILL_FOR).toEpochMilli();
        if (points.getFirst()[2] > since) {
            return false;  // not running long enough to say
        }
        double[] latest = points.getLast();
        for (int i = points.size() - 1; i >= 0; i--) {
            double[] p = points.get(i);
            if (DriveService.metres(p[0], p[1], latest[0], latest[1]) > STILL_M) {
                return false;
            }
            if (p[2] <= since) {
                return true;
            }
        }
        return true;
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }
}

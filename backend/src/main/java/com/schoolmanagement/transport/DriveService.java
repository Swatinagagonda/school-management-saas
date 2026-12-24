package com.schoolmanagement.transport;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bus tracking, step T2 (owner, 2026-12-24, V92): the driver's own trip screen. A driver sees only the buses they
 * drive; starts a morning or evening trip on one of their routes (one running trip per bus); their phone sends the
 * bus's location while the trip runs; they (or the attendant on the same phone) tick children on and off; they end
 * the trip. Before the first trip they agree to a short notice (DPDP). Everything stays inside the school wall.
 */
@Service
public class DriveService {

    /** The notice a driver agrees to before their first trip; a change of wording is a new version. */
    public static final String NOTICE_VERSION = "DRIVER-NOTICE-2026-12";
    public static final List<String> NOTICE = List.of(
            "While a trip is running, this phone sends the bus's location to the school every few seconds. Never "
                    + "when no trip is running.",
            "Only the school and the families of the children on your bus see where the bus is, and only during the trip.",
            "The locations are deleted after 30 days; the trips and the children's boarding after 90 days.",
            "You can ask the school office about this at any time.");
    public static final String NOTICE_AGREEMENT = "I understand, and I agree.";

    /** A point off by more than this many metres is skipped. */
    public static final int MAX_ACCURACY_M = 100;
    /** Within this many metres of a stop, the bus has reached it. */
    public static final int AT_STOP_M = 150;
    /** At most this many points in one send (a phone that was offline sends what it kept). */
    public static final int MAX_POINTS = 120;

    public enum Direction { MORNING, EVENING }

    public record RouteChoice(UUID routeId, String name, LocalTime morningStart, LocalTime eveningStart, int stops,
                              int children) {
    }

    public record BusChoice(UUID busId, String busNumber, List<RouteChoice> routes) {
    }

    public record Home(boolean noticeAgreed, List<String> notice, String agreement, List<BusChoice> buses,
                       UUID runningTripId) {
    }

    public record StartRequest(@NotNull(message = "Choose the route") UUID routeId,
                               @NotNull(message = "Choose morning or evening") Direction direction) {
    }

    public record Point(@NotNull BigDecimal latitude, @NotNull BigDecimal longitude, Integer accuracy, Integer speed,
                        Instant at) {
    }

    public record PointsRequest(@NotNull @Size(max = MAX_POINTS) List<@Valid Point> points) {
    }

    public record TickRequest(Boolean boarded, Boolean dropped) {
    }

    public record Child(UUID studentId, String name, Instant boardedAt, Instant droppedAt) {
    }

    public record TripStop(UUID stopId, int position, String name, BigDecimal latitude, BigDecimal longitude,
                           LocalTime time, boolean reached, List<Child> children) {
    }

    public record TripView(UUID tripId, String busNumber, String routeName, Direction direction, Instant startedAt,
                           Instant endedAt, String endReason, Instant lastSeenAt, UUID nextStopId, List<TripStop> stops) {
    }

    private record Trip(long id, UUID uuid, long schoolId, long busId, long routeId, long driverId, Direction direction,
                        Instant startedAt, Instant endedAt, String endReason, Instant lastSeenAt, String busNumber,
                        String routeName) {
    }

    private final JdbcTemplate jdbc;
    private final CurrentUser currentUser;
    private final TransportRouteRepository routeRecords;
    private final RouteStopRepository stopRecords;

    public DriveService(JdbcTemplate jdbc, CurrentUser currentUser, TransportRouteRepository routeRecords,
                        RouteStopRepository stopRecords) {
        this.jdbc = jdbc;
        this.currentUser = currentUser;
        this.routeRecords = routeRecords;
        this.stopRecords = stopRecords;
    }

    /**
     * A stop's time, read through its own record: times are written through the records (Hibernate, with the app's
     * jdbc time zone), so they are read the same way, never straight from the column.
     */
    private LocalTime stopTime(UUID stop, Direction direction) {
        RouteStop s = stopRecords.findByUuid(stop).orElseThrow();
        return direction == Direction.MORNING ? s.getMorningTime() : s.getEveningTime();
    }

    // =====================================================================

    @Transactional(readOnly = true)
    public Home home() {
        long me = myStaffId();
        boolean agreed = agreed(me);
        Map<Long, BusChoice> buses = new LinkedHashMap<>();
        Map<Long, List<RouteChoice>> routesByBus = new LinkedHashMap<>();
        jdbc.query("""
                SELECT b.id AS bus_id, b.uuid AS bus_uuid, b.bus_number, r.uuid AS route_uuid, r.name, r.morning_start,
                       r.evening_start,
                       (SELECT COUNT(*) FROM transport_stops s WHERE s.route_id = r.id) AS stops,
                       (SELECT COUNT(*) FROM student_transport t WHERE t.route_id = r.id) AS children
                  FROM transport_buses b
                  LEFT JOIN transport_routes r ON r.bus_id = b.id AND r.active
                 WHERE b.driver_id = ? AND b.active
                 ORDER BY b.bus_number, r.name""",
                rs -> {
                    long busId = rs.getLong("bus_id");
                    List<RouteChoice> routes = routesByBus.computeIfAbsent(busId, k -> new ArrayList<>());
                    if (!buses.containsKey(busId)) {
                        buses.put(busId, new BusChoice(rs.getObject("bus_uuid", UUID.class), rs.getString("bus_number"), routes));
                    }
                    UUID route = rs.getObject("route_uuid", UUID.class);
                    if (route != null) {
                        // Times through the route's own record, as the office saved them.
                        TransportRoute r = routeRecords.findByUuid(route).orElseThrow();
                        routes.add(new RouteChoice(route, rs.getString("name"), r.getMorningStart(), r.getEveningStart(),
                                rs.getInt("stops"), rs.getInt("children")));
                    }
                }, me);
        UUID running = jdbc.query("SELECT uuid FROM transport_trips WHERE driver_id = ? AND ended_at IS NULL ORDER BY started_at DESC LIMIT 1",
                (rs, n) -> rs.getObject("uuid", UUID.class), me).stream().findFirst().orElse(null);
        return new Home(agreed, NOTICE, NOTICE_AGREEMENT, List.copyOf(buses.values()), running);
    }

    @Transactional
    public Home agree() {
        long me = myStaffId();
        jdbc.update("""
                INSERT INTO transport_driver_notices (school_id, staff_id, notice_version, agreed_at) VALUES (?, ?, ?, ?)
                ON CONFLICT (staff_id) DO UPDATE SET notice_version = EXCLUDED.notice_version, agreed_at = EXCLUDED.agreed_at""",
                TenantContext.require(), me, NOTICE_VERSION, Timestamp.from(Instant.now()));
        return home();
    }

    @Transactional
    public TripView start(StartRequest request) {
        long me = myStaffId();
        if (!agreed(me)) {
            throw new BusinessRuleException("Read the notice and agree to it before your first trip.");
        }
        record Pick(long routeId, long busId, boolean mine, boolean active, boolean busActive) {
        }
        Pick pick = jdbc.query("""
                SELECT r.id AS route_id, b.id AS bus_id, b.driver_id = ? AS mine, r.active, b.active AS bus_active
                  FROM transport_routes r JOIN transport_buses b ON b.id = r.bus_id WHERE r.uuid = ?""",
                (rs, n) -> new Pick(rs.getLong("route_id"), rs.getLong("bus_id"), rs.getBoolean("mine"),
                        rs.getBoolean("active"), rs.getBoolean("bus_active")), me, request.routeId())
                .stream().findFirst().orElseThrow(() -> ResourceNotFoundException.of("Route", request.routeId()));
        if (!pick.mine()) {
            throw new AccessDeniedException("This route's bus has another driver.");
        }
        if (!pick.active() || !pick.busActive()) {
            throw new BusinessRuleException("This route or its bus is not running now.");
        }
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO transport_trips (uuid, school_id, bus_id, route_id, driver_id, direction, started_at,
                                                 created_at, created_by, updated_at, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'driver', ?, 'driver')""",
                    uuid, TenantContext.require(), pick.busId(), pick.routeId(), me, request.direction().name(), now, now, now);
        } catch (DuplicateKeyException running) {
            throw new BusinessRuleException("This bus already has a trip running. End it first.");
        }
        return trip(uuid);
    }

    @Transactional(readOnly = true)
    public TripView trip(UUID tripId) {
        Trip t = mine(tripId);
        return view(t);
    }

    /** The points the phone kept since its last send. Only while the trip runs; poor points are skipped. */
    @Transactional
    public TripView locations(UUID tripId, PointsRequest request) {
        Trip t = mine(tripId);
        if (t.endedAt() != null) {
            throw new BusinessRuleException("This trip has ended.");
        }
        Instant now = Instant.now();
        Point last = null;
        Instant lastAt = null;
        for (Point p : request.points()) {
            if (p.accuracy() != null && p.accuracy() > MAX_ACCURACY_M) {
                continue;
            }
            double lat = p.latitude().doubleValue();
            double lng = p.longitude().doubleValue();
            if (lat < 6 || lat > 38 || lng < 68 || lng > 98) {
                continue;
            }
            // A phone's clock may be wrong: never before the trip, never in the future.
            Instant at = p.at() == null || p.at().isAfter(now) || p.at().isBefore(t.startedAt()) ? now : p.at();
            jdbc.update("""
                    INSERT INTO transport_locations (school_id, trip_id, recorded_at, latitude, longitude, accuracy_m, speed_kmh)
                    VALUES (?, ?, ?, ?, ?, ?, ?)""",
                    t.schoolId(), t.id(), Timestamp.from(at), scale(p.latitude()), scale(p.longitude()),
                    clamp(p.accuracy()), clamp(p.speed()));
            if (lastAt == null || !at.isBefore(lastAt)) {
                last = p;
                lastAt = at;
            }
        }
        if (last != null) {
            jdbc.update("""
                    UPDATE transport_trips SET last_seen_at = ?, last_latitude = ?, last_longitude = ?, updated_at = ?
                     WHERE id = ? AND (last_seen_at IS NULL OR last_seen_at <= ?)""",
                    Timestamp.from(lastAt), scale(last.latitude()), scale(last.longitude()), Timestamp.from(now), t.id(),
                    Timestamp.from(lastAt));
        }
        return view(mine(tripId));
    }

    /** Boarded or dropped, set or cleared; only on a running trip, only for a child on this route. */
    @Transactional
    public TripView tick(UUID tripId, UUID studentId, TickRequest request) {
        Trip t = mine(tripId);
        if (t.endedAt() != null) {
            throw new BusinessRuleException("This trip has ended.");
        }
        Long student = jdbc.query("""
                SELECT st.id FROM students st JOIN student_transport x ON x.student_id = st.id
                 WHERE st.uuid = ? AND x.route_id = ?""", (rs, n) -> rs.getLong("id"), studentId, t.routeId())
                .stream().findFirst().orElseThrow(() -> ResourceNotFoundException.of("Child on this route", studentId));
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO transport_boarding (school_id, trip_id, student_id) VALUES (?, ?, ?)
                ON CONFLICT (trip_id, student_id) DO NOTHING""", t.schoolId(), t.id(), student);
        if (request.boarded() != null) {
            jdbc.update("UPDATE transport_boarding SET boarded_at = ? WHERE trip_id = ? AND student_id = ?",
                    request.boarded() ? now : null, t.id(), student);
        }
        if (request.dropped() != null) {
            jdbc.update("UPDATE transport_boarding SET dropped_at = ? WHERE trip_id = ? AND student_id = ?",
                    request.dropped() ? now : null, t.id(), student);
        }
        return view(t);
    }

    @Transactional
    public TripView end(UUID tripId) {
        Trip t = mine(tripId);
        if (t.endedAt() == null) {
            Timestamp now = Timestamp.from(Instant.now());
            jdbc.update("UPDATE transport_trips SET ended_at = ?, end_reason = 'ENDED', updated_at = ? WHERE id = ? AND ended_at IS NULL",
                    now, now, t.id());
        }
        return view(mine(tripId));
    }

    // =====================================================================

    /** The current user's staff record; a driver's sign-in is always linked to one. */
    private long myStaffId() {
        return jdbc.query("SELECT id FROM staff WHERE user_id = ? AND school_id = ?", (rs, n) -> rs.getLong("id"),
                currentUser.id(), TenantContext.require()).stream().findFirst()
                .orElseThrow(() -> new AccessDeniedException("Your sign-in is not linked to a staff record."));
    }

    private boolean agreed(long staffId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM transport_driver_notices WHERE staff_id = ? AND notice_version = ?",
                Integer.class, staffId, NOTICE_VERSION);
        return n != null && n > 0;
    }

    /** A trip of this driver's; anyone else's is "not found", so nothing about it leaks. */
    private Trip mine(UUID tripId) {
        long me = myStaffId();
        return jdbc.query("""
                SELECT t.id, t.uuid, t.school_id, t.bus_id, t.route_id, t.driver_id, t.direction, t.started_at, t.ended_at,
                       t.end_reason, t.last_seen_at, b.bus_number, r.name AS route_name
                  FROM transport_trips t JOIN transport_buses b ON b.id = t.bus_id JOIN transport_routes r ON r.id = t.route_id
                 WHERE t.uuid = ? AND t.driver_id = ?""",
                (rs, n) -> new Trip(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getLong("school_id"),
                        rs.getLong("bus_id"), rs.getLong("route_id"), rs.getLong("driver_id"),
                        Direction.valueOf(rs.getString("direction")), instant(rs.getTimestamp("started_at")),
                        instant(rs.getTimestamp("ended_at")), rs.getString("end_reason"),
                        instant(rs.getTimestamp("last_seen_at")), rs.getString("bus_number"), rs.getString("route_name")),
                tripId, me).stream().findFirst().orElseThrow(() -> ResourceNotFoundException.of("Trip", tripId));
    }

    private TripView view(Trip t) {
        record StopRow(long id, UUID uuid, int position, String name, BigDecimal lat, BigDecimal lng, LocalTime time) {
        }
        List<StopRow> stops = new ArrayList<>(jdbc.query(
                "SELECT id, uuid, position, name, latitude, longitude FROM transport_stops"
                        + " WHERE route_id = ? ORDER BY position",
                (rs, n) -> new StopRow(rs.getLong("id"), rs.getObject("uuid", UUID.class), rs.getInt("position"),
                        rs.getString("name"), rs.getBigDecimal("latitude"), rs.getBigDecimal("longitude"),
                        stopTime(rs.getObject("uuid", UUID.class), t.direction())), t.routeId()));
        if (t.direction() == Direction.EVENING) {
            java.util.Collections.reverse(stops);  // from school, the last stop first
        }
        Map<Long, List<Child>> children = new LinkedHashMap<>();
        jdbc.query("""
                SELECT x.stop_id, st.uuid, st.first_name || ' ' || st.last_name AS name, b.boarded_at, b.dropped_at
                  FROM student_transport x
                  JOIN students st ON st.id = x.student_id AND st.status = 'ACTIVE' AND st.deleted_at IS NULL
                  LEFT JOIN transport_boarding b ON b.student_id = st.id AND b.trip_id = ?
                 WHERE x.route_id = ?
                 ORDER BY st.first_name, st.last_name""",
                rs -> {
                    children.computeIfAbsent(rs.getLong("stop_id"), k -> new ArrayList<>()).add(new Child(
                            rs.getObject("uuid", UUID.class), rs.getString("name"),
                            instant(rs.getTimestamp("boarded_at")), instant(rs.getTimestamp("dropped_at"))));
                }, t.id(), t.routeId());

        // Which stops the bus has come within AT_STOP_M metres of, during this trip.
        List<double[]> points = jdbc.query("SELECT latitude, longitude FROM transport_locations WHERE trip_id = ?",
                (rs, n) -> new double[] {rs.getDouble("latitude"), rs.getDouble("longitude")}, t.id());
        int furthest = -1;
        for (int i = 0; i < stops.size(); i++) {
            StopRow s = stops.get(i);
            for (double[] p : points) {
                if (metres(p[0], p[1], s.lat().doubleValue(), s.lng().doubleValue()) <= AT_STOP_M) {
                    furthest = i;
                    break;
                }
            }
        }
        List<TripStop> out = new ArrayList<>();
        for (int i = 0; i < stops.size(); i++) {
            StopRow s = stops.get(i);
            out.add(new TripStop(s.uuid(), s.position(), s.name(), s.lat(), s.lng(), s.time(), i <= furthest,
                    children.getOrDefault(s.id(), List.of())));
        }
        UUID next = t.endedAt() == null && furthest + 1 < stops.size() ? stops.get(furthest + 1).uuid() : null;
        return new TripView(t.uuid(), t.busNumber(), t.routeName(), t.direction(), t.startedAt(), t.endedAt(),
                t.endReason(), t.lastSeenAt(), next, out);
    }

    /** Distance in metres between two points (haversine). */
    static double metres(double lat1, double lng1, double lat2, double lng2) {
        double r = 6_371_000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.sqrt(a));
    }

    private static BigDecimal scale(BigDecimal v) {
        return v.setScale(6, RoundingMode.HALF_UP);
    }

    private static Integer clamp(Integer v) {
        return v == null ? null : Math.max(0, Math.min(v, Short.MAX_VALUE));
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }


    /** Used by the jobs: how long a trip may go with no point before it ends by itself. */
    static Instant silentSince(Instant now) {
        return now.minus(3, ChronoUnit.HOURS);
    }
}

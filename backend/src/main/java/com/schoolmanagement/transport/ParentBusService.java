package com.schoolmanagement.transport;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.portal.PortalAccessResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Bus tracking, step T3 (owner, 2026-12-24): a parent's live view of their own child's bus. The child is found only
 * through the parent's own portal links (anything else is "not found"). The bus's place is shown only while a trip
 * runs on the child's route; for a little while after it ends, only that it ended. A parent sees their own child's
 * boarding, never another child's, never an address, and the bus number but not the driver's phone. Students get
 * nothing (the endpoint needs portal:parent).
 */
@Service
public class ParentBusService {

    /** Within this many metres, the bus is "arriving". */
    public static final int ARRIVING_M = 500;
    /** How long after a trip ends the parent still sees that it ended. */
    public static final Duration SHOW_ENDED_FOR = Duration.ofMinutes(30);
    /** Speeds outside this range (km/h) are not believed when working out the arrival time. */
    static final double SLOWEST_KMH = 12;
    static final double FASTEST_KMH = 60;
    static final double USUAL_KMH = 20;

    public enum Step { STARTED, ON_THE_WAY, TWO_STOPS_AWAY, ARRIVING, AT_STOP, PASSED, REACHED_SCHOOL, TRIP_ENDED }

    public record StopPin(String name, BigDecimal latitude, BigDecimal longitude, boolean mine) {
    }

    public record LiveTrip(DriveService.Direction direction, Instant startedAt, Instant endedAt, Instant lastSeenAt,
                           BigDecimal busLatitude, BigDecimal busLongitude, Step step, Integer minutesAway,
                           Integer stopsAway, Instant boardedAt, Instant droppedAt) {
    }

    public record ChildBus(UUID childId, String childName, boolean onBus, String busNumber, String routeName,
                           String stopName, LocalTime stopMorningTime, LocalTime stopEveningTime,
                           LocalTime morningStart, LocalTime eveningStart, List<StopPin> stops, LiveTrip trip) {
    }

    private record StopRow(long id, String name, BigDecimal lat, BigDecimal lng) {
    }

    private final PortalAccessResolver access;
    private final JdbcTemplate jdbc;
    private final TransportRouteRepository routeRecords;
    private final RouteStopRepository stopRecords;

    public ParentBusService(PortalAccessResolver access, JdbcTemplate jdbc, TransportRouteRepository routeRecords,
                            RouteStopRepository stopRecords) {
        this.access = access;
        this.jdbc = jdbc;
        this.routeRecords = routeRecords;
        this.stopRecords = stopRecords;
    }

    @Transactional(readOnly = true)
    public ChildBus bus(UUID childId) {
        Student child = access.child(childId).getStudent();
        record Assigned(long routeId, long stopId, String routeName, String busNumber, LocalTime morningStart,
                        LocalTime eveningStart, String stopName, LocalTime stopMorning, LocalTime stopEvening) {
        }
        Assigned a = jdbc.query("""
                SELECT r.id AS route_id, s.id AS stop_id, r.name AS route_name, b.bus_number, r.morning_start,
                       r.evening_start, s.name AS stop_name, s.morning_time, s.evening_time
                  FROM student_transport x
                  JOIN transport_routes r ON r.id = x.route_id
                  JOIN transport_stops s ON s.id = x.stop_id
                  LEFT JOIN transport_buses b ON b.id = r.bus_id
                 WHERE x.student_id = ?""",
                (rs, n) -> {
                    // Times through the records, as the office saved them (never straight from the columns).
                    TransportRoute r = routeRecords.findById(rs.getLong("route_id")).orElseThrow();
                    RouteStop s = stopRecords.findById(rs.getLong("stop_id")).orElseThrow();
                    return new Assigned(rs.getLong("route_id"), rs.getLong("stop_id"), rs.getString("route_name"),
                            rs.getString("bus_number"), r.getMorningStart(), r.getEveningStart(), rs.getString("stop_name"),
                            s.getMorningTime(), s.getEveningTime());
                },
                child.getId()).stream().findFirst().orElse(null);
        if (a == null) {
            return new ChildBus(child.getUuid(), child.fullName(), false, null, null, null, null, null, null, null,
                    List.of(), null);
        }
        List<StopRow> stops = jdbc.query(
                "SELECT id, name, latitude, longitude FROM transport_stops WHERE route_id = ? ORDER BY position",
                (rs, n) -> new StopRow(rs.getLong("id"), rs.getString("name"), rs.getBigDecimal("latitude"),
                        rs.getBigDecimal("longitude")), a.routeId());
        List<StopPin> pins = stops.stream()
                .map(s -> new StopPin(s.name(), s.lat(), s.lng(), s.id() == a.stopId())).toList();
        return new ChildBus(child.getUuid(), child.fullName(), true, a.busNumber(), a.routeName(), a.stopName(),
                a.stopMorning(), a.stopEvening(), a.morningStart(), a.eveningStart(), pins,
                live(a.routeId(), a.stopId(), child.getId(), stops));
    }

    /** The running trip on this route; or one that ended a little while ago, without the bus's place. */
    private LiveTrip live(long routeId, long myStopId, long studentId, List<StopRow> routeStops) {
        Instant now = Instant.now();
        record TripRow(long id, DriveService.Direction direction, Instant startedAt, Instant endedAt, Instant lastSeenAt,
                       BigDecimal lat, BigDecimal lng) {
        }
        TripRow t = jdbc.query("""
                SELECT id, direction, started_at, ended_at, last_seen_at, last_latitude, last_longitude
                  FROM transport_trips
                 WHERE route_id = ? AND (ended_at IS NULL OR ended_at >= ?)
                 ORDER BY (ended_at IS NULL) DESC, started_at DESC LIMIT 1""",
                (rs, n) -> new TripRow(rs.getLong("id"), DriveService.Direction.valueOf(rs.getString("direction")),
                        instant(rs.getTimestamp("started_at")), instant(rs.getTimestamp("ended_at")),
                        instant(rs.getTimestamp("last_seen_at")), rs.getBigDecimal("last_latitude"),
                        rs.getBigDecimal("last_longitude")),
                routeId, Timestamp.from(now.minus(SHOW_ENDED_FOR))).stream().findFirst().orElse(null);
        if (t == null) {
            return null;
        }
        Instant boarded = null;
        Instant dropped = null;
        for (Instant[] b : jdbc.query("SELECT boarded_at, dropped_at FROM transport_boarding WHERE trip_id = ? AND student_id = ?",
                (rs, n) -> new Instant[] {instant(rs.getTimestamp("boarded_at")), instant(rs.getTimestamp("dropped_at"))},
                t.id(), studentId)) {
            boarded = b[0];
            dropped = b[1];
        }
        if (t.endedAt() != null) {
            Step step = t.direction() == DriveService.Direction.MORNING ? Step.REACHED_SCHOOL : Step.TRIP_ENDED;
            return new LiveTrip(t.direction(), t.startedAt(), t.endedAt(), null, null, null, step, null, null, boarded, dropped);
        }

        // The stops in the order the bus reaches them on this trip; which it has reached; where the child's stop is.
        List<StopRow> order = new ArrayList<>(routeStops);
        if (t.direction() == DriveService.Direction.EVENING) {
            Collections.reverse(order);
        }
        List<double[]> points = jdbc.query("SELECT latitude, longitude, recorded_at FROM transport_locations WHERE trip_id = ? ORDER BY recorded_at",
                (rs, n) -> new double[] {rs.getDouble("latitude"), rs.getDouble("longitude"), rs.getTimestamp("recorded_at").getTime()},
                t.id());
        int furthest = -1;
        for (int i = 0; i < order.size(); i++) {
            for (double[] p : points) {
                if (DriveService.metres(p[0], p[1], order.get(i).lat().doubleValue(), order.get(i).lng().doubleValue())
                        <= DriveService.AT_STOP_M) {
                    furthest = i;
                    break;
                }
            }
        }
        int mine = -1;
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).id() == myStopId) {
                mine = i;
            }
        }
        if (t.lat() == null || mine < 0) {
            return new LiveTrip(t.direction(), t.startedAt(), null, t.lastSeenAt(), t.lat(), t.lng(), Step.STARTED, null,
                    null, boarded, dropped);
        }
        double busLat = t.lat().doubleValue();
        double busLng = t.lng().doubleValue();
        StopRow my = order.get(mine);
        double here = DriveService.metres(busLat, busLng, my.lat().doubleValue(), my.lng().doubleValue());
        if (here <= DriveService.AT_STOP_M) {
            return new LiveTrip(t.direction(), t.startedAt(), null, t.lastSeenAt(), t.lat(), t.lng(), Step.AT_STOP, 0, 0,
                    boarded, dropped);
        }
        if (furthest >= mine) {
            return new LiveTrip(t.direction(), t.startedAt(), null, t.lastSeenAt(), t.lat(), t.lng(), Step.PASSED, null,
                    null, boarded, dropped);
        }
        // Along the route: from the bus to the next stop, then stop to stop as far as the child's.
        int next = furthest + 1;
        double metres = DriveService.metres(busLat, busLng, order.get(next).lat().doubleValue(), order.get(next).lng().doubleValue());
        for (int i = next; i < mine; i++) {
            metres += DriveService.metres(order.get(i).lat().doubleValue(), order.get(i).lng().doubleValue(),
                    order.get(i + 1).lat().doubleValue(), order.get(i + 1).lng().doubleValue());
        }
        int minutes = (int) Math.max(1, Math.ceil(metres / 1000 / speed(points, now) * 60));
        int stopsAway = mine - furthest;
        Step step = here <= ARRIVING_M ? Step.ARRIVING
                : stopsAway <= 2 ? Step.TWO_STOPS_AWAY
                : Step.ON_THE_WAY;
        return new LiveTrip(t.direction(), t.startedAt(), null, t.lastSeenAt(), t.lat(), t.lng(), step, minutes, stopsAway,
                boarded, dropped);
    }

    /** The bus's speed over its last 5 minutes of points, in km/h, kept within believable bounds. */
    static double speed(List<double[]> points, Instant now) {
        long since = now.minus(Duration.ofMinutes(5)).toEpochMilli();
        double metres = 0;
        long first = -1;
        long last = -1;
        double[] previous = null;
        for (double[] p : points) {
            if (p[2] < since) {
                continue;
            }
            if (previous != null) {
                metres += DriveService.metres(previous[0], previous[1], p[0], p[1]);
            } else {
                first = (long) p[2];
            }
            last = (long) p[2];
            previous = p;
        }
        if (previous == null || last - first < 60_000) {
            return USUAL_KMH;
        }
        double kmh = metres / 1000 / ((last - first) / 3_600_000.0);
        return Math.max(SLOWEST_KMH, Math.min(FASTEST_KMH, kmh));
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

}

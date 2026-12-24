package com.schoolmanagement.transport;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.validation.PhoneNumber;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Bus tracking, step T1 (owner, 2026-12-24, V91): the school's buses, routes and stops, and which stop each child
 * uses. Every change carries the version the person saw; a branch admin's own campus is filled in by the database.
 * Families will only ever see a stop's name, never a child's home address (DPDP).
 */
@Service
public class TransportService {

    public static final int MAX_STOPS = 100;

    public record BusRequest(
            @NotBlank(message = "Give the bus number") @Size(max = 20) String busNumber,
            @NotNull(message = "Give the number of seats") @Min(value = 1, message = "A bus has at least 1 seat")
            @Max(value = 120, message = "A bus can have at most 120 seats") Integer seats,
            UUID driverId,
            @Size(max = 120) String attendantName,
            @Size(max = 30) String attendantPhone,
            Boolean active,
            UUID campusId,
            Long version) {
    }

    public record BusView(UUID id, String busNumber, int seats, UUID driverId, String driverName, String driverPhone,
                          String attendantName, String attendantPhone, boolean active, UUID campusId, String campusName,
                          long routes, long version) {
    }

    public record RouteRequest(
            @NotBlank(message = "Give the route a name") @Size(max = 80) String name,
            UUID busId,
            LocalTime morningStart,
            LocalTime eveningStart,
            Boolean active,
            UUID campusId,
            Long version) {
    }

    public record StopRequest(
            /** An existing stop's id, to keep it (and the children on it); none for a new stop. */
            UUID id,
            @NotBlank(message = "Give every stop a name") @Size(max = 80) String name,
            @NotNull(message = "Put every stop on the map") @DecimalMin("6") @DecimalMax("38") BigDecimal latitude,
            @NotNull(message = "Put every stop on the map") @DecimalMin("68") @DecimalMax("98") BigDecimal longitude,
            LocalTime morningTime,
            LocalTime eveningTime) {
    }

    /** A route's stops, in order, all at once (with the route's version seen). */
    public record StopsRequest(@NotNull @Size(max = MAX_STOPS) List<@Valid StopRequest> stops, Long version) {
    }

    public record StopView(UUID id, int position, String name, BigDecimal latitude, BigDecimal longitude,
                           LocalTime morningTime, LocalTime eveningTime, long students) {
    }

    public record RouteView(UUID id, String name, UUID busId, String busNumber, LocalTime morningStart,
                            LocalTime eveningStart, boolean active, UUID campusId, String campusName,
                            List<StopView> stops, long students, long version) {
    }

    public record AssignRequest(@NotNull(message = "Choose the route") UUID routeId,
                                @NotNull(message = "Choose the stop") UUID stopId) {
    }

    /** A child, their class, and their route and stop if they use the bus. */
    public record StudentRow(UUID studentId, String name, String admissionNumber, String className, String sectionName,
                             UUID routeId, String routeName, UUID stopId, String stopName) {
    }

    private final BusRepository buses;
    private final TransportRouteRepository routes;
    private final RouteStopRepository stops;
    private final StudentTransportRepository assignments;
    private final StaffRepository staff;
    private final StudentRepository students;
    private final CampusRepository campuses;
    private final CurrentUser currentUser;
    private final AcademicStructureService academics;
    private final JdbcTemplate jdbc;
    private final EntityManager em;

    public TransportService(BusRepository buses, TransportRouteRepository routes, RouteStopRepository stops,
                            StudentTransportRepository assignments, StaffRepository staff, StudentRepository students,
                            CampusRepository campuses, CurrentUser currentUser, AcademicStructureService academics,
                            JdbcTemplate jdbc, EntityManager em) {
        this.buses = buses;
        this.routes = routes;
        this.stops = stops;
        this.assignments = assignments;
        this.staff = staff;
        this.students = students;
        this.campuses = campuses;
        this.currentUser = currentUser;
        this.academics = academics;
        this.jdbc = jdbc;
        this.em = em;
    }

    // =====================================================================
    // Buses
    // =====================================================================

    @Transactional(readOnly = true)
    public List<BusView> buses() {
        return buses.findAllOrdered().stream().map(this::view).toList();
    }

    @Transactional
    public BusView addBus(BusRequest r) {
        Bus bus = new Bus();
        describe(bus, r);
        bus.setCampus(campus(r.campusId()));
        Bus saved = buses.saveAndFlush(bus);
        em.refresh(saved);
        return view(saved);
    }

    @Transactional
    public BusView updateBus(UUID id, BusRequest r) {
        Bus bus = findBus(id);
        sameVersion(bus.getVersion(), r.version(), Bus.class, id);
        describe(bus, r);
        if (r.campusId() != null || ownCampus() == null) {
            bus.setCampus(campus(r.campusId()));
        }
        return view(buses.saveAndFlush(bus));
    }

    @Transactional
    public void deleteBus(UUID id, Long version) {
        Bus bus = findBus(id);
        sameVersion(bus.getVersion(), version, Bus.class, id);
        long used = routes.countByBus(bus);
        if (used > 0) {
            throw new BusinessRuleException("Bus " + bus.getBusNumber() + " runs " + used + (used == 1 ? " route" : " routes")
                    + "; give the route another bus first, or mark this bus not in use.");
        }
        buses.delete(bus);
        buses.flush();
    }

    private void describe(Bus bus, BusRequest r) {
        String number = clean(r.busNumber()).toUpperCase(java.util.Locale.ROOT);
        if (buses.countSameNumber(number, bus.getId() == null ? -1 : bus.getId()) > 0) {
            throw new BusinessRuleException("Bus " + number + " is already listed.");
        }
        String phone = blank(r.attendantPhone());
        if (phone != null && !new PhoneNumber.Validator().isValid(phone, null)) {
            throw new BusinessRuleException("Enter a valid phone number for the attendant.");
        }
        Staff driver = r.driverId() == null ? null
                : staff.findByUuid(r.driverId()).orElseThrow(() -> ResourceNotFoundException.of("Driver", r.driverId()));
        bus.describe(number, r.seats(), driver, blank(r.attendantName()), phone, r.active() == null || r.active());
    }

    private BusView view(Bus b) {
        Staff d = b.getDriver();
        Campus c = b.getCampus();
        return new BusView(b.getUuid(), b.getBusNumber(), b.getSeats(), d == null ? null : d.getUuid(),
                d == null ? null : d.fullName(), d == null ? null : d.getPhone(), b.getAttendantName(),
                b.getAttendantPhone(), b.isActive(), c == null ? null : c.getUuid(), c == null ? null : c.getName(),
                b.getId() == null ? 0 : routes.countByBus(b), b.getVersion() == null ? 0 : b.getVersion());
    }

    // =====================================================================
    // Routes and stops
    // =====================================================================

    @Transactional(readOnly = true)
    public List<RouteView> routes() {
        return routes.findAllOrdered().stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public RouteView route(UUID id) {
        return view(findRoute(id));
    }

    @Transactional
    public RouteView addRoute(RouteRequest r) {
        TransportRoute route = new TransportRoute();
        describe(route, r);
        route.setCampus(campus(r.campusId()));
        TransportRoute saved = routes.saveAndFlush(route);
        em.refresh(saved);
        return view(saved);
    }

    @Transactional
    public RouteView updateRoute(UUID id, RouteRequest r) {
        TransportRoute route = findRoute(id);
        sameVersion(route.getVersion(), r.version(), TransportRoute.class, id);
        describe(route, r);
        if (r.campusId() != null || ownCampus() == null) {
            route.setCampus(campus(r.campusId()));
        }
        return view(routes.saveAndFlush(route));
    }

    @Transactional
    public void deleteRoute(UUID id, Long version) {
        TransportRoute route = findRoute(id);
        sameVersion(route.getVersion(), version, TransportRoute.class, id);
        long children = assignments.countByRoute(route);
        if (children > 0) {
            throw new BusinessRuleException(children + (children == 1 ? " child uses " : " children use ") + route.getName()
                    + "; move them to another route first.");
        }
        routes.delete(route);
        routes.flush();
    }

    /**
     * A route's stops, in order, all at once: existing stops (by id) are kept with their children and moved; new ones
     * are added; a stop left out is removed, unless children use it (they must be moved first).
     */
    @Transactional
    public RouteView saveStops(UUID routeId, StopsRequest r) {
        TransportRoute route = findRoute(routeId);
        sameVersion(route.getVersion(), r.version(), TransportRoute.class, routeId);
        Map<UUID, RouteStop> current = new HashMap<>();
        for (RouteStop s : stops.findByRouteOrderByPositionAsc(route)) {
            current.put(s.getUuid(), s);
        }
        Set<UUID> kept = new HashSet<>();
        Set<String> names = new HashSet<>();
        List<RouteStop> ordered = new ArrayList<>();
        int position = 0;
        for (StopRequest s : r.stops()) {
            String name = clean(s.name());
            if (!names.add(name.toLowerCase(java.util.Locale.ROOT))) {
                throw new BusinessRuleException("Two stops are called " + name + "; give each stop its own name.");
            }
            RouteStop stop;
            if (s.id() != null) {
                stop = current.get(s.id());
                if (stop == null) {
                    throw ResourceNotFoundException.of("Stop", s.id());
                }
                kept.add(s.id());
            } else {
                stop = new RouteStop(route);
            }
            stop.describe(++position, name, s.latitude().setScale(6, RoundingMode.HALF_UP),
                    s.longitude().setScale(6, RoundingMode.HALF_UP), s.morningTime(), s.eveningTime());
            ordered.add(stop);
        }
        for (RouteStop gone : current.values()) {
            if (kept.contains(gone.getUuid())) {
                continue;
            }
            long children = assignments.countByStop(gone);
            if (children > 0) {
                throw new BusinessRuleException(children + (children == 1 ? " child uses " : " children use ") + gone.getName()
                        + "; move them to another stop before removing it.");
            }
            stops.delete(gone);
        }
        stops.flush();
        stops.saveAll(ordered);
        stops.flush();
        // Touch the route so its version moves on: the next save of its stops must have seen this one.
        // Increments now (not at commit), so the version sent back is the one the next save must carry.
        em.lock(route, jakarta.persistence.LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return view(route);
    }

    private void describe(TransportRoute route, RouteRequest r) {
        String name = clean(r.name());
        if (routes.countSameName(name, route.getId() == null ? -1 : route.getId()) > 0) {
            throw new BusinessRuleException("There is already a route called " + name + ".");
        }
        Bus bus = r.busId() == null ? null : findBus(r.busId());
        route.describe(name, bus, r.morningStart(), r.eveningStart(), r.active() == null || r.active());
    }

    private RouteView view(TransportRoute route) {
        List<StopView> list = new ArrayList<>();
        long total = 0;
        if (route.getId() != null) {
            Map<Long, Long> perStop = new HashMap<>();
            jdbc.query("SELECT stop_id, COUNT(*) AS n FROM student_transport WHERE route_id = ? GROUP BY stop_id",
                    rs -> {
                        perStop.put(rs.getLong("stop_id"), rs.getLong("n"));
                    }, route.getId());
            for (RouteStop s : stops.findByRouteOrderByPositionAsc(route)) {
                long n = perStop.getOrDefault(s.getId(), 0L);
                total += n;
                list.add(new StopView(s.getUuid(), s.getPosition(), s.getName(), s.getLatitude(), s.getLongitude(),
                        s.getMorningTime(), s.getEveningTime(), n));
            }
        }
        Bus bus = route.getBus();
        Campus c = route.getCampus();
        return new RouteView(route.getUuid(), route.getName(), bus == null ? null : bus.getUuid(),
                bus == null ? null : bus.getBusNumber(), route.getMorningStart(), route.getEveningStart(),
                route.isActive(), c == null ? null : c.getUuid(), c == null ? null : c.getName(), list, total,
                route.getVersion() == null ? 0 : route.getVersion());
    }

    // =====================================================================
    // Which stop each child uses
    // =====================================================================

    /**
     * The children enrolled this year, in one class section or (with none given) in every class, class by class, with
     * their route and stop if they use the bus (owner, 2026-12-24: "all" as well as one class).
     */
    @Transactional(readOnly = true)
    public List<StudentRow> students(UUID sectionId) {
        AcademicSession year = academics.requireCurrentSession();
        return jdbc.query("""
                SELECT st.uuid AS student_id, st.first_name || ' ' || st.last_name AS name, st.admission_number,
                       c.name AS class_name, sec.name AS section_name,
                       r.uuid AS route_id, r.name AS route_name, sp.uuid AS stop_id, sp.name AS stop_name
                  FROM enrollments e
                  JOIN sections sec ON sec.id = e.section_id
                  JOIN school_classes c ON c.id = sec.class_id
                  JOIN students st ON st.id = e.student_id AND st.status = 'ACTIVE' AND st.deleted_at IS NULL
                  LEFT JOIN student_transport t ON t.student_id = st.id
                  LEFT JOIN transport_routes r ON r.id = t.route_id
                  LEFT JOIN transport_stops sp ON sp.id = t.stop_id
                 WHERE e.school_id = ? AND e.session_id = ? AND e.status = 'ENROLLED'
                   AND (CAST(? AS UUID) IS NULL OR sec.uuid = CAST(? AS UUID))
                 ORDER BY c.numeric_level, c.display_order, c.name, sec.name, st.first_name, st.last_name""",
                (rs, n) -> new StudentRow(rs.getObject("student_id", UUID.class), rs.getString("name"),
                        rs.getString("admission_number"), rs.getString("class_name"), rs.getString("section_name"),
                        rs.getObject("route_id", UUID.class), rs.getString("route_name"),
                        rs.getObject("stop_id", UUID.class), rs.getString("stop_name")),
                TenantContext.require(), year.getId(), sectionId, sectionId);
    }

    @Transactional
    public StudentRow assign(UUID studentId, AssignRequest r) {
        Student student = students.findByUuid(studentId).orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        TransportRoute route = findRoute(r.routeId());
        RouteStop stop = stops.findByUuid(r.stopId()).orElseThrow(() -> ResourceNotFoundException.of("Stop", r.stopId()));
        if (!stop.getRoute().getId().equals(route.getId())) {
            throw new BusinessRuleException(stop.getName() + " is not a stop on " + route.getName() + ".");
        }
        StudentTransport t = assignments.findByStudent(student).orElseGet(() -> new StudentTransport(student));
        t.use(route, stop);
        assignments.saveAndFlush(t);
        return new StudentRow(student.getUuid(), student.fullName(), null, null, null, route.getUuid(), route.getName(),
                stop.getUuid(), stop.getName());
    }

    /** The child no longer uses the bus. */
    @Transactional
    public void unassign(UUID studentId) {
        Student student = students.findByUuid(studentId).orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        assignments.findByStudent(student).ifPresent(t -> {
            assignments.delete(t);
            assignments.flush();
        });
    }

    // =====================================================================

    private Bus findBus(UUID id) {
        return buses.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Bus", id));
    }

    private TransportRoute findRoute(UUID id) {
        return routes.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Route", id));
    }

    private Long ownCampus() {
        return currentUser.principal().map(UserPrincipal::getCampusId).orElse(null);
    }

    /** The campus chosen, or none (the whole school). A branch admin's own campus is filled in by the database. */
    private Campus campus(UUID campusId) {
        if (ownCampus() != null || campusId == null) {
            return null;
        }
        return campuses.findByUuid(campusId).orElseThrow(() -> ResourceNotFoundException.of("Campus", campusId));
    }

    private static void sameVersion(Long current, Long seen, Class<?> type, UUID id) {
        if (seen == null || !seen.equals(current)) {
            throw new ObjectOptimisticLockingFailureException(type, id);
        }
    }

    private static String clean(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    private static String blank(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}

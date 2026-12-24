package com.schoolmanagement.transport;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Bus tracking, step T5 (owner, 2026-12-24): the office's live view (warnings on the screen only), the trips list and
 * a trip's detail and replay; transport:manage only; the school wall.
 *
 * <p>Route North on KA 01: Gate (12.960, 77.590), then Lake View (12.980, 77.610), whose morning time is set half an
 * hour before now, so a bus that has not reached it is late. Asha waits at Lake View.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Transport: the office's live view and trips")
class TransportLiveTest {

    private static final String T = "/api/v1/transport";
    private static final String D = "/api/v1/drive";
    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;
    @Autowired private StaffService staffService;
    @Autowired private TransportJobs jobs;

    private PortalFixture fixture;
    private SchoolRef school;
    private Long principal;
    private Long driver;
    private String bus;
    private String route;
    private StudentRef asha;

    @BeforeEach
    void setUp() throws Exception {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Live A");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        driver = ready(hireDriver(school, "Raju"));
        bus = body(principal, post(T + "/buses").contentType(MediaType.APPLICATION_JSON).content(
                "{\"busNumber\":\"KA 01\",\"seats\":40,\"driverId\":\"" + staffUuid(driver) + "\"}"), 201).get("id").asText();
        JsonNode r = body(principal, post(T + "/routes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North\",\"busId\":\"" + bus + "\"}"), 201);
        route = r.get("id").asText();
        String halfHourAgo = LocalTime.now(INDIA).minusMinutes(30).withSecond(0).withNano(0).toString();
        JsonNode stops = body(principal, put(T + "/routes/" + route + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + r.get("version").asLong() + ",\"stops\":["
                        + "{\"name\":\"Gate\",\"latitude\":12.96,\"longitude\":77.59},"
                        + "{\"name\":\"Lake View\",\"latitude\":12.98,\"longitude\":77.61,\"morningTime\":\"" + halfHourAgo + "\"}]}"), 200);
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        body(principal, put(T + "/students/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + route + "\",\"stopId\":\"" + stops.get("stops").get(1).get("id").asText() + "\"}"), 200);
        body(driver, post(D + "/notice"), 200);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("a running bus on the live list: where it is, its next stop, its children; late; not moving; no signal")
    void liveAndWarnings() throws Exception {
        assertThat(body(principal, get(T + "/live"), 200)).as("no trip running").isEmpty();
        String trip = startMorning();
        // Ten minutes and more at the gate, within 50 m: the bus has not moved.
        addPoint(trip, 12.9601, 77.5901, Instant.now().minus(12, ChronoUnit.MINUTES));
        addPoint(trip, 12.9602, 77.5902, Instant.now().minus(1, ChronoUnit.MINUTES));
        JsonNode live = body(principal, get(T + "/live"), 200);
        assertThat(live).hasSize(1);
        JsonNode b = live.get(0);
        assertThat(b.get("busNumber").asText()).isEqualTo("KA 01");
        assertThat(b.get("driverName").asText()).startsWith("Raju");
        assertThat(b.get("nextStop").asText()).as("Gate is reached").isEqualTo("Lake View");
        assertThat(b.get("children").asInt()).isEqualTo(1);
        assertThat(new BigDecimal(b.get("latitude").asText())).isEqualByComparingTo("12.9602");
        if (LocalTime.now(INDIA).isAfter(LocalTime.of(0, 45))) {   // the planned time is today's, half an hour ago
            assertThat(b.get("warnings").get("lateMinutes").asInt()).isBetween(29, 31);
        }
        assertThat(b.get("warnings").get("notMoving").asBoolean()).isTrue();
        assertThat(b.get("warnings").get("noSignal").asBoolean()).isFalse();

        // Six minutes with nothing from the phone: no signal.
        fixture.run(school, () -> jdbc.update(
                "UPDATE transport_trips SET last_seen_at = NOW() - INTERVAL '6 minutes' WHERE uuid = ?", UUID.fromString(trip)));
        JsonNode silent = body(principal, get(T + "/live"), 200).get(0).get("warnings");
        assertThat(silent.get("noSignal").asBoolean()).isTrue();
        assertThat(silent.get("notMoving").asBoolean()).as("not both").isFalse();
    }

    @Test
    @DisplayName("trips: listed by day, bus and route; a trip's stops reached, children ticked and not, and its path; after 30 days no replay")
    void tripsAndReplay() throws Exception {
        String trip = startMorning();
        addPoint(trip, 12.9601, 77.5901, Instant.now().minus(3, ChronoUnit.MINUTES));
        body(driver, put(D + "/trips/" + trip + "/children/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"boarded\":true}"), 200);
        body(driver, post(D + "/trips/" + trip + "/end"), 200);

        JsonNode all = body(principal, get(T + "/trips"), 200);
        assertThat(all).hasSize(1);
        assertThat(all.get(0).get("boarded").asInt()).isEqualTo(1);
        assertThat(all.get(0).get("endReason").asText()).isEqualTo("ENDED");
        assertThat(body(principal, get(T + "/trips").param("busId", bus), 200)).hasSize(1);
        assertThat(body(principal, get(T + "/trips").param("routeId", UUID.randomUUID().toString()), 200)).isEmpty();
        String yesterday = LocalDate.now(INDIA).minusDays(1).toString();
        assertThat(body(principal, get(T + "/trips").param("from", yesterday).param("to", yesterday), 200)).isEmpty();

        JsonNode detail = body(principal, get(T + "/trips/" + trip), 200);
        assertThat(detail.get("stops").get(0).get("name").asText()).isEqualTo("Gate");
        assertThat(detail.get("stops").get(0).get("reachedAt").isNull()).as("Gate reached").isFalse();
        assertThat(detail.get("stops").get(1).has("reachedAt") && !detail.get("stops").get(1).get("reachedAt").isNull()).isFalse();
        assertThat(detail.get("children").get(0).get("name").asText()).startsWith("Asha");
        assertThat(detail.get("children").get(0).get("boardedAt").isNull()).isFalse();
        assertThat(detail.get("replayKept").asBoolean()).isTrue();
        assertThat(detail.get("path")).hasSize(1);

        jobs.removeOld(school.id(), Instant.now().plus(31, ChronoUnit.DAYS), false);
        JsonNode later = body(principal, get(T + "/trips/" + trip), 200);
        assertThat(later.get("replayKept").asBoolean()).as("the points are gone after 30 days").isFalse();
        assertThat(later.get("children").get(0).get("boardedAt").isNull()).as("the trip itself stays for 90").isFalse();
    }

    @Test
    @DisplayName("only transport:manage: a driver, a parent and an admin without the switch are refused; another school sees nothing")
    void whoSees() throws Exception {
        String trip = startMorning();
        assertThat(send(driver, get(T + "/live")).getStatus()).isEqualTo(403);
        GuardianRef mother = fixture.guardianOf(school, asha, "Lata");
        fixture.grantPortalAccess(school, mother.linkId());
        Long parent = ready(fixture.parentAccount(school, mother));
        assertThat(send(parent, get(T + "/live")).getStatus()).isEqualTo(403);
        Long admin = ready(fixture.adminId(school));
        assertThat(send(admin, get(T + "/trips")).getStatus()).isEqualTo(403);

        SchoolRef other = fixture.school("Live B");
        Long otherPrincipal = ready(fixture.accountWithRoles(other, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        assertThat(body(otherPrincipal, get(T + "/live"), 200)).isEmpty();
        assertThat(body(otherPrincipal, get(T + "/trips"), 200)).isEmpty();
        assertThat(send(otherPrincipal, get(T + "/trips/" + trip)).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("not moving needs 10 minutes of points within 50 m")
    void still() {
        Instant now = Instant.parse("2026-12-24T02:00:00Z");
        long t = now.toEpochMilli();
        assertThat(TransportLiveService.still(List.of(), now)).isFalse();
        assertThat(TransportLiveService.still(List.of(new double[] {12.96, 77.59, t - 660_000}, new double[] {12.9601, 77.5901, t - 30_000}), now)).isTrue();
        assertThat(TransportLiveService.still(List.of(new double[] {12.96, 77.59, t - 660_000}, new double[] {12.97, 77.60, t - 30_000}), now))
                .as("it moved a kilometre").isFalse();
        assertThat(TransportLiveService.still(List.of(new double[] {12.96, 77.59, t - 120_000}), now)).as("too soon to say").isFalse();
    }

    // =====================================================================

    private String startMorning() throws Exception {
        return body(driver, post(D + "/trips").contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + route + "\",\"direction\":\"MORNING\"}"), 201).get("tripId").asText();
    }

    /** A point as the phone would have sent it at that time (the API never dates a point before now's trip start). */
    private void addPoint(String trip, double lat, double lng, Instant at) {
        fixture.run(school, () -> {
            jdbc.update("UPDATE transport_trips SET started_at = LEAST(started_at, ?), created_at = LEAST(created_at, ?) WHERE uuid = ?",
                    java.sql.Timestamp.from(at), java.sql.Timestamp.from(at), UUID.fromString(trip));
            jdbc.update("""
                    INSERT INTO transport_locations (school_id, trip_id, recorded_at, latitude, longitude, accuracy_m)
                    SELECT school_id, id, ?, ?, ?, 10 FROM transport_trips WHERE uuid = ?""",
                    java.sql.Timestamp.from(at), lat, lng, UUID.fromString(trip));
            jdbc.update("""
                    UPDATE transport_trips SET last_seen_at = ?, last_latitude = ?, last_longitude = ?
                     WHERE uuid = ? AND (last_seen_at IS NULL OR last_seen_at <= ?)""",
                    java.sql.Timestamp.from(at), lat, lng, UUID.fromString(trip), java.sql.Timestamp.from(at));
        });
    }

    private Long hireDriver(SchoolRef s, String first) {
        String email = first.toLowerCase() + "." + UUID.randomUUID().toString().substring(0, 8) + "@drive.test";
        fixture.as(s, () -> staffService.hire(new StaffRequest(
                first, "Driver", Gender.MALE, "+919845000444", "Driver",
                StaffType.NON_TEACHING, LocalDate.of(2020, 4, 1), LocalDate.of(1985, 5, 20),
                null, null, null, null, null, null, 5,
                new BigDecimal("20000.00"),
                new CreateLoginRequest(email, "DriverPass12345!", "DRIVER"))));
        return fixture.as(s, () -> userRepository.findByEmailAndSchoolId(email, s.id()).orElseThrow().getId());
    }

    private UUID staffUuid(Long userId) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> jdbc.queryForObject(
                "SELECT uuid FROM staff WHERE user_id = ?", UUID.class, userId)));
    }

    private JsonNode body(Long user, MockHttpServletRequestBuilder request, int status) throws Exception {
        MockHttpServletResponse reply = send(user, request);
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(status);
        return json.readTree(reply.getContentAsString());
    }

    private Long ready(Long userId) {
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", userId);
        return userId;
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}

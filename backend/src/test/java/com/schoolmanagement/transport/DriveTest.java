package com.schoolmanagement.transport;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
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
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Bus tracking, step T2 (owner, 2026-12-24, V92): the Driver role; the driver's own buses only; the notice before the
 * first trip; one running trip per bus; locations only during a trip, poor points skipped; the next stop; boarding
 * ticks; ending; the jobs (no signal for 3 hours, 30 and 90 days); the school wall.
 *
 * <p>Route North on bus KA 01 (driver Raju): Temple Road (12.9716, 77.5946), then Market Circle (12.9750, 77.6000).
 * Asha waits at Temple Road.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Transport: the driver's trips")
class DriveTest {

    private static final String T = "/api/v1/transport";
    private static final String D = "/api/v1/drive";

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
    private SchoolRef other;
    private Long principal;
    private Long raju;
    private Long ravi;
    private String route;
    private String templeRoad;
    private String marketCircle;
    private StudentRef asha;

    @BeforeEach
    void setUp() throws Exception {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Drive A");
        other = fixture.school("Drive B");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        raju = ready(driver(school, "Raju"));
        ravi = ready(driver(school, "Ravi"));

        String bus = body(principal, post(T + "/buses").contentType(MediaType.APPLICATION_JSON).content(
                "{\"busNumber\":\"KA 01\",\"seats\":40,\"driverId\":\"" + staffUuid(raju) + "\"}"), 201).get("id").asText();
        body(principal, post(T + "/buses").contentType(MediaType.APPLICATION_JSON).content(
                "{\"busNumber\":\"KA 02\",\"seats\":40,\"driverId\":\"" + staffUuid(ravi) + "\"}"), 201);
        JsonNode r = body(principal, post(T + "/routes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North\",\"busId\":\"" + bus + "\"}"), 201);
        route = r.get("id").asText();
        JsonNode stops = body(principal, put(T + "/routes/" + route + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + r.get("version").asLong() + ",\"stops\":["
                        + "{\"name\":\"Temple Road\",\"latitude\":12.9716,\"longitude\":77.5946,\"morningTime\":\"07:20\"},"
                        + "{\"name\":\"Market Circle\",\"latitude\":12.975,\"longitude\":77.6,\"morningTime\":\"07:30\"}]}"), 200);
        templeRoad = stops.get("stops").get(0).get("id").asText();
        marketCircle = stops.get("stops").get(1).get("id").asText();
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        body(principal, put(T + "/students/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + route + "\",\"stopId\":\"" + templeRoad + "\"}"), 200);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the Driver role can be given; a driver sees only their own bus and routes; others are refused the screen")
    void roleAndHome() throws Exception {
        JsonNode home = body(raju, get(D), 200);
        assertThat(home.get("noticeAgreed").asBoolean()).isFalse();
        assertThat(home.get("buses")).hasSize(1);
        assertThat(home.get("buses").get(0).get("busNumber").asText()).isEqualTo("KA 01");
        assertThat(home.get("buses").get(0).get("routes").get(0).get("name").asText()).isEqualTo("North");
        assertThat(home.get("buses").get(0).get("routes").get(0).get("children").asInt()).isEqualTo(1);
        assertThat(body(ravi, get(D), 200).get("buses").get(0).get("busNumber").asText()).isEqualTo("KA 02");

        assertThat(send(principal, get(D)).getStatus()).as("the principal doesn't drive").isEqualTo(403);
        assertThat(send(raju, get(T + "/buses")).getStatus()).as("a driver can't manage transport").isEqualTo(403);
    }

    @Test
    @DisplayName("the notice first; then one running trip per bus; not another driver's route")
    void startingTrips() throws Exception {
        MockHttpServletResponse early = send(raju, start(route, "MORNING"));
        assertThat(early.getStatus()).isEqualTo(422);
        assertThat(early.getContentAsString()).contains("notice");
        assertThat(body(raju, post(D + "/notice"), 200).get("noticeAgreed").asBoolean()).isTrue();

        JsonNode trip = body(raju, start(route, "MORNING"), 201);
        assertThat(trip.get("busNumber").asText()).isEqualTo("KA 01");
        assertThat(trip.get("stops").get(0).get("name").asText()).isEqualTo("Temple Road");
        assertThat(trip.get("stops").get(0).get("time").asText()).as("the time as the office entered it").startsWith("07:20");
        assertThat(trip.get("nextStopId").asText()).isEqualTo(templeRoad);
        assertThat(body(raju, get(D), 200).get("runningTripId").asText()).isEqualTo(trip.get("tripId").asText());

        assertThat(send(raju, start(route, "EVENING")).getStatus()).as("one running trip per bus").isEqualTo(422);
        body(ravi, post(D + "/notice"), 200);
        assertThat(send(ravi, start(route, "MORNING")).getStatus()).as("Ravi doesn't drive KA 01").isEqualTo(403);
        assertThat(send(ravi, get(D + "/trips/" + trip.get("tripId").asText())).getStatus())
                .as("another driver's trip is not found").isEqualTo(404);
    }

    @Test
    @DisplayName("locations during the trip; poor or far-away points skipped; the next stop moves on; the evening goes backwards")
    void locationsAndNextStop() throws Exception {
        body(raju, post(D + "/notice"), 200);
        String trip = body(raju, start(route, "MORNING"), 201).get("tripId").asText();
        JsonNode after = body(raju, post(D + "/trips/" + trip + "/locations").contentType(MediaType.APPLICATION_JSON).content(
                "{\"points\":["
                        + "{\"latitude\":12.9717,\"longitude\":77.5947,\"accuracy\":12},"      // at Temple Road
                        + "{\"latitude\":12.9800,\"longitude\":77.7000,\"accuracy\":500},"     // too inaccurate
                        + "{\"latitude\":51.5,\"longitude\":-0.12,\"accuracy\":5}"             // not in India
                        + "]}"), 200);
        assertThat(after.get("stops").get(0).get("reached").asBoolean()).isTrue();
        assertThat(after.get("nextStopId").asText()).isEqualTo(marketCircle);
        assertThat(after.get("lastSeenAt").isNull()).isFalse();
        Long kept = TenantContext.runAs(school.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM transport_locations", Long.class)));
        assertThat(kept).as("only the good point").isEqualTo(1);

        JsonNode ended = body(raju, post(D + "/trips/" + trip + "/end"), 200);
        assertThat(ended.get("endReason").asText()).isEqualTo("ENDED");
        assertThat(send(raju, post(D + "/trips/" + trip + "/locations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"points\":[{\"latitude\":12.97,\"longitude\":77.59}]}")).getStatus()).as("not after it ends").isEqualTo(422);

        JsonNode evening = body(raju, start(route, "EVENING"), 201);
        assertThat(evening.get("stops").get(0).get("name").asText()).as("from school, the last stop first").isEqualTo("Market Circle");
    }

    @Test
    @DisplayName("boarding: ticked and unticked on a running trip; only a child on this route")
    void boarding() throws Exception {
        body(raju, post(D + "/notice"), 200);
        String trip = body(raju, start(route, "MORNING"), 201).get("tripId").asText();
        JsonNode on = body(raju, put(D + "/trips/" + trip + "/children/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"boarded\":true}"), 200);
        JsonNode child = on.get("stops").get(0).get("children").get(0);
        assertThat(child.get("name").asText()).startsWith("Asha");
        assertThat(child.get("boardedAt").isNull()).isFalse();
        JsonNode dropped = body(raju, put(D + "/trips/" + trip + "/children/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dropped\":true}"), 200);
        assertThat(dropped.get("stops").get(0).get("children").get(0).get("droppedAt").isNull()).isFalse();
        JsonNode undone = body(raju, put(D + "/trips/" + trip + "/children/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"boarded\":false}"), 200);
        JsonNode u = undone.get("stops").get(0).get("children").get(0);
        assertThat(u.get("boardedAt") == null || u.get("boardedAt").isNull()).as("a wrong tick can be taken back").isTrue();

        StudentRef bala = fixture.enrolled(school, "Bala", school.sectionA());
        assertThat(send(raju, put(D + "/trips/" + trip + "/children/" + bala.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"boarded\":true}")).getStatus()).as("Bala doesn't use this route").isEqualTo(404);
    }

    @Test
    @DisplayName("the jobs: a trip silent for 3 hours ends by itself; points after 30 days and trips after 90 go; a dry run removes nothing")
    void jobs() throws Exception {
        body(raju, post(D + "/notice"), 200);
        String trip = body(raju, start(route, "MORNING"), 201).get("tripId").asText();
        body(raju, post(D + "/trips/" + trip + "/locations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"points\":[{\"latitude\":12.9717,\"longitude\":77.5947}]}"), 200);
        Instant fourHoursOn = Instant.now().plus(4, ChronoUnit.HOURS);
        assertThat(jobs.endSilentTrips(school.id(), fourHoursOn)).isEqualTo(1);
        assertThat(body(raju, get(D + "/trips/" + trip), 200).get("endReason").asText()).isEqualTo("NO_SIGNAL");

        Instant later = Instant.now().plus(31, ChronoUnit.DAYS);
        assertThat(jobs.removeOld(school.id(), later, true)).containsExactly(1, 0);
        assertThat(jobs.removeOld(school.id(), later, false)).containsExactly(1, 0);
        assertThat(jobs.removeOld(school.id(), Instant.now().plus(91, ChronoUnit.DAYS), false)).containsExactly(0, 1);
        assertThat(send(raju, get(D + "/trips/" + trip)).getStatus()).isEqualTo(404);
        assertThat(jobs.removeOld(other.id(), later, false)).as("another school's run is its own").containsExactly(0, 0);
    }

    @Test
    @DisplayName("the school wall: another school's driver sees nothing of this school's buses or trips")
    void schoolWall() throws Exception {
        body(raju, post(D + "/notice"), 200);
        String trip = body(raju, start(route, "MORNING"), 201).get("tripId").asText();
        Long stranger = ready(driver(other, "Sita"));
        assertThat(body(stranger, get(D), 200).get("buses")).isEmpty();
        assertThat(send(stranger, get(D + "/trips/" + trip)).getStatus()).isEqualTo(404);
        body(stranger, post(D + "/notice"), 200);
        assertThat(send(stranger, start(route, "MORNING")).getStatus()).isEqualTo(404);
    }

    // =====================================================================

    /** A staff member hired with the Driver role, as the office does it. */
    private Long driver(SchoolRef s, String first) {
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

    private MockHttpServletRequestBuilder start(String routeId, String direction) {
        return post(D + "/trips").contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + routeId + "\",\"direction\":\"" + direction + "\"}");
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

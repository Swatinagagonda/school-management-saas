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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Bus tracking, step T3 (owner, 2026-12-24): a parent's live view of their own child's bus.
 *
 * <p>Route North, morning: Gate (12.960, 77.590), Market (12.970, 77.600), then Lake View (12.980, 77.610), about 1.5
 * km apart. Asha waits at Lake View; Bala at Gate.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Transport: a parent's live view of their child's bus")
class ParentBusTest {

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

    private PortalFixture fixture;
    private SchoolRef school;
    private Long principal;
    private Long driver;
    private Long ashaParent;
    private Long balaParent;
    private Long ashaHerself;
    private StudentRef asha;
    private StudentRef bala;
    private String route;

    @BeforeEach
    void setUp() throws Exception {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Parent bus");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        driver = ready(hireDriver(school, "Raju"));
        String bus = body(principal, post(T + "/buses").contentType(MediaType.APPLICATION_JSON).content(
                "{\"busNumber\":\"KA 01\",\"seats\":40,\"driverId\":\"" + staffUuid(driver) + "\"}"), 201).get("id").asText();
        JsonNode r = body(principal, post(T + "/routes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North\",\"busId\":\"" + bus + "\",\"morningStart\":\"07:15\"}"), 201);
        route = r.get("id").asText();
        JsonNode stops = body(principal, put(T + "/routes/" + route + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + r.get("version").asLong() + ",\"stops\":["
                        + "{\"name\":\"Gate\",\"latitude\":12.96,\"longitude\":77.59},"
                        + "{\"name\":\"Market\",\"latitude\":12.97,\"longitude\":77.6},"
                        + "{\"name\":\"Lake View\",\"latitude\":12.98,\"longitude\":77.61,\"morningTime\":\"07:40\"}]}"), 200);
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        bala = fixture.enrolled(school, "Bala", school.sectionA());
        assign(asha, stops.get("stops").get(2).get("id").asText());
        assign(bala, stops.get("stops").get(0).get("id").asText());

        GuardianRef mother = fixture.guardianOf(school, asha, "Lata");
        fixture.grantPortalAccess(school, mother.linkId());
        ashaParent = ready(fixture.parentAccount(school, mother));
        GuardianRef other = fixture.guardianOf(school, bala, "Usha");
        fixture.grantPortalAccess(school, other.linkId());
        balaParent = ready(fixture.parentAccount(school, other));
        ashaHerself = ready(fixture.studentAccount(school, asha));
        body(driver, post(D + "/notice"), 200);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("no trip: the route, the child's stop and the usual time; no bus place; stop names only")
    void noTrip() throws Exception {
        JsonNode b = body(ashaParent, get(bus(asha)), 200);
        assertThat(b.get("onBus").asBoolean()).isTrue();
        assertThat(b.get("busNumber").asText()).isEqualTo("KA 01");
        assertThat(b.get("stopName").asText()).isEqualTo("Lake View");
        assertThat(b.get("morningStart").asText()).startsWith("07:15");
        assertThat(b.get("stops")).hasSize(3);
        assertThat(b.get("stops").get(2).get("mine").asBoolean()).isTrue();
        assertThat(b.has("trip") && !b.get("trip").isNull()).as("no trip running").isFalse();
        assertThat(b.toString()).doesNotContain("Bala", "+91", "address");
    }

    @Test
    @DisplayName("the steps as the bus comes: started, two stops away, arriving, at the stop, passed; the arrival time")
    void stepsAndArrival() throws Exception {
        String trip = body(driver, post(D + "/trips").contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + route + "\",\"direction\":\"MORNING\"}"), 201).get("tripId").asText();
        assertThat(step()).isEqualTo("STARTED");

        point(trip, 12.9601, 77.5901);                               // at Gate
        JsonNode atGate = body(ashaParent, get(bus(asha)), 200).get("trip");
        assertThat(atGate.get("step").asText()).isEqualTo("TWO_STOPS_AWAY");
        assertThat(atGate.get("stopsAway").asInt()).isEqualTo(2);
        assertThat(atGate.get("minutesAway").asInt()).as("about 3 km at a usual 20 km/h").isBetween(7, 11);
        assertThat(new BigDecimal(atGate.get("busLatitude").asText())).isEqualByComparingTo(new BigDecimal("12.9601"));

        point(trip, 12.9775, 77.6075);                               // about 390 m before Lake View
        assertThat(step()).isEqualTo("ARRIVING");
        point(trip, 12.9799, 77.6099);                               // at Lake View
        assertThat(step()).isEqualTo("AT_STOP");
        point(trip, 12.9900, 77.6200);                               // on towards school
        assertThat(step()).isEqualTo("PASSED");

        body(driver, post(D + "/trips/" + trip + "/end"), 200);
        JsonNode ended = body(ashaParent, get(bus(asha)), 200).get("trip");
        assertThat(ended.get("step").asText()).isEqualTo("REACHED_SCHOOL");
        assertThat(ended.has("busLatitude") && !ended.get("busLatitude").isNull()).as("no place after the trip").isFalse();
    }

    @Test
    @DisplayName("boarding: a parent sees their own child's, and nobody else's")
    void boarding() throws Exception {
        String trip = body(driver, post(D + "/trips").contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + route + "\",\"direction\":\"MORNING\"}"), 201).get("tripId").asText();
        body(driver, put(D + "/trips/" + trip + "/children/" + bala.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"boarded\":true}"), 200);
        JsonNode mine = body(ashaParent, get(bus(asha)), 200).get("trip");
        assertThat(mine.has("boardedAt") && !mine.get("boardedAt").isNull()).as("Asha has not boarded").isFalse();
        JsonNode theirs = body(balaParent, get(bus(bala)), 200).get("trip");
        assertThat(theirs.get("boardedAt").isNull()).as("Bala's parent sees Bala boarded").isFalse();
    }

    @Test
    @DisplayName("own child only: another parent, a student and another school are refused; a child not on the bus says so")
    void ownChildOnly() throws Exception {
        assertThat(send(balaParent, get(bus(asha))).getStatus()).isEqualTo(404);
        assertThat(send(ashaHerself, get(bus(asha))).getStatus()).as("students get nothing").isEqualTo(403);
        assertThat(send(principal, get(bus(asha))).getStatus()).isEqualTo(403);

        SchoolRef other = fixture.school("Parent bus B");
        StudentRef farah = fixture.enrolled(other, "Farah", other.sectionA());
        GuardianRef farahMother = fixture.guardianOf(other, farah, "Zara");
        fixture.grantPortalAccess(other, farahMother.linkId());
        Long stranger = ready(fixture.parentAccount(other, farahMother));
        assertThat(send(stranger, get(bus(asha))).getStatus()).isEqualTo(404);
        assertThat(body(stranger, get(bus(farah)), 200).get("onBus").asBoolean()).as("not on any bus").isFalse();
    }

    @Test
    @DisplayName("the speed comes from the last 5 minutes of points, kept within believable bounds")
    void speed() {
        Instant now = Instant.parse("2026-12-24T02:00:00Z");
        long t0 = now.minusSeconds(240).toEpochMilli();
        // 2 km in 4 minutes is 30 km/h.
        List<double[]> points = List.of(new double[] {12.96, 77.59, t0}, new double[] {12.978, 77.59, t0 + 240_000});
        assertThat(ParentBusService.speed(points, now)).isBetween(29.0, 31.0);
        assertThat(ParentBusService.speed(List.of(), now)).isEqualTo(ParentBusService.USUAL_KMH);
        List<double[]> standing = List.of(new double[] {12.96, 77.59, t0}, new double[] {12.96, 77.59, t0 + 240_000});
        assertThat(ParentBusService.speed(standing, now)).as("a bus stopped in traffic is not 0 km/h").isEqualTo(ParentBusService.SLOWEST_KMH);
    }

    // =====================================================================

    private String bus(StudentRef child) {
        return "/api/v1/portal/children/" + child.uuid() + "/bus";
    }

    private String step() throws Exception {
        return body(ashaParent, get(bus(asha)), 200).get("trip").get("step").asText();
    }

    private void point(String trip, double lat, double lng) throws Exception {
        body(driver, post(D + "/trips/" + trip + "/locations").contentType(MediaType.APPLICATION_JSON)
                .content("{\"points\":[{\"latitude\":" + lat + ",\"longitude\":" + lng + ",\"accuracy\":10}]}"), 200);
    }

    private void assign(StudentRef child, String stopId) throws Exception {
        body(principal, put(T + "/students/" + child.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + route + "\",\"stopId\":\"" + stopId + "\"}"), 200);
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

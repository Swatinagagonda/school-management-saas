package com.schoolmanagement.transport;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.access.AdminFeature;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Bus tracking, step T1 (owner, 2026-12-24, V91): buses, routes, stops in order on the map, and each child's stop;
 * the edit conflict; the school wall; only transport:manage (an admin only once the principal turns Transport on);
 * read-only mode.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Transport: buses, routes, stops and children's stops")
class TransportTest {

    private static final String T = "/api/v1/transport";

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef schoolA;
    private SchoolRef schoolB;
    private Long principalA;
    private Long principalB;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Transport A");
        schoolB = fixture.school("Transport B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("buses: added with a driver; the number once each (capitals ignored); checked; the edit conflict; a bus on a route stays")
    void buses() throws Exception {
        Long driverUser = fixture.teacher(schoolA, "Raju");
        UUID driver = TenantContext.runAs(schoolA.id(), () -> tx.execute(s -> jdbc.queryForObject(
                "SELECT uuid FROM staff WHERE user_id = ?", UUID.class, driverUser)));
        JsonNode bus = body(principalA, post(T + "/buses").contentType(MediaType.APPLICATION_JSON).content(
                "{\"busNumber\":\"ka 01 ab 1234\",\"seats\":40,\"driverId\":\"" + driver + "\","
                        + "\"attendantName\":\"Lakshmi\",\"attendantPhone\":\"+919845000333\"}"), 201);
        assertThat(bus.get("busNumber").asText()).isEqualTo("KA 01 AB 1234");
        assertThat(bus.get("driverName").asText()).startsWith("Raju");
        assertThat(send(principalA, post(T + "/buses").contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"KA 01 AB 1234\",\"seats\":30}")).getStatus()).as("the same number").isEqualTo(422);
        assertThat(send(principalA, post(T + "/buses").contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"KA 02\",\"seats\":0}")).getStatus()).isEqualTo(400);
        assertThat(send(principalA, post(T + "/buses").contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"KA 03\",\"seats\":30,\"attendantPhone\":\"call me\"}")).getStatus()).isEqualTo(422);

        String id = bus.get("id").asText();
        JsonNode changed = body(principalA, put(T + "/buses/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"KA 01 AB 1234\",\"seats\":45,\"version\":" + bus.get("version").asLong() + "}"));
        assertThat(changed.get("seats").asInt()).isEqualTo(45);
        assertThat(send(principalA, put(T + "/buses/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"KA 01 AB 1234\",\"seats\":50,\"version\":" + bus.get("version").asLong() + "}"))
                .getStatus()).as("someone changed it first").isEqualTo(409);

        body(principalA, post(T + "/routes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North\",\"busId\":\"" + id + "\",\"morningStart\":\"07:15\"}"), 201);
        MockHttpServletResponse used = send(principalA, delete(T + "/buses/" + id).param("version", changed.get("version").asText()));
        assertThat(used.getStatus()).isEqualTo(422);
        assertThat(used.getContentAsString()).contains("runs 1 route");
    }

    @Test
    @DisplayName("stops: saved in order with pins; reordered keeping their children; a stop with children can't go; names once; pins in India")
    void stops() throws Exception {
        JsonNode route = body(principalA, post(T + "/routes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"North\",\"morningStart\":\"07:15\",\"eveningStart\":\"15:30\"}"), 201);
        String id = route.get("id").asText();
        JsonNode saved = body(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + route.get("version").asLong() + ",\"stops\":["
                        + stop(null, "Temple Road", "12.971600", "77.594600", "07:20")
                        + "," + stop(null, "Market Circle", "12.975000", "77.600000", "07:30")
                        + "," + stop(null, "Lake View", "12.980000", "77.610000", "07:40") + "]}"));
        assertThat(saved.get("stops")).hasSize(3);
        assertThat(saved.get("stops").get(1).get("name").asText()).isEqualTo("Market Circle");
        assertThat(saved.get("stops").get(1).get("position").asInt()).isEqualTo(2);

        String temple = saved.get("stops").get(0).get("id").asText();
        String market = saved.get("stops").get(1).get("id").asText();
        String lake = saved.get("stops").get(2).get("id").asText();
        StudentRef asha = fixture.enrolled(schoolA, "Asha", schoolA.sectionA());
        body(principalA, put(T + "/students/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + id + "\",\"stopId\":\"" + market + "\"}"));

        long v = saved.get("version").asLong();
        JsonNode reordered = body(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + v + ",\"stops\":[" + stop(lake, "Lake View", "12.980000", "77.610000", "07:20")
                        + "," + stop(market, "Market Circle", "12.975000", "77.600000", "07:30")
                        + "," + stop(temple, "Temple Road", "12.971600", "77.594600", "07:40") + "]}"));
        assertThat(reordered.get("stops").get(0).get("name").asText()).isEqualTo("Lake View");
        assertThat(reordered.get("stops").get(1).get("students").asInt()).as("Asha stays on Market Circle").isEqualTo(1);
        assertThat(reordered.get("version").asLong()).as("each save moves the version on").isGreaterThan(v);

        MockHttpServletResponse stale = send(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + v + ",\"stops\":[]}"));
        assertThat(stale.getStatus()).as("someone changed the stops first").isEqualTo(409);

        long v2 = reordered.get("version").asLong();
        MockHttpServletResponse withChild = send(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + v2 + ",\"stops\":[" + stop(lake, "Lake View", "12.980000", "77.610000", null) + "]}"));
        assertThat(withChild.getStatus()).isEqualTo(422);
        assertThat(withChild.getContentAsString()).contains("1 child uses Market Circle");

        assertThat(send(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + v2 + ",\"stops\":[" + stop(null, "Gate", "12.98", "77.61", null) + ","
                        + stop(null, "gate", "12.99", "77.62", null) + "]}")).getStatus()).as("two stops called Gate").isEqualTo(422);
        assertThat(send(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + v2 + ",\"stops\":[" + stop(null, "Far away", "51.5", "-0.12", null) + "]}"))
                .getStatus()).as("a pin outside India").isEqualTo(400);

        JsonNode dropped = body(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + v2 + ",\"stops\":[" + stop(market, "Market Circle", "12.975000", "77.600000", "07:30") + "]}"));
        assertThat(dropped.get("stops")).as("the stops nobody uses can go").hasSize(1);
    }

    @Test
    @DisplayName("children: a class's list with each child's route and stop; a stop must be on the route; taken off the bus")
    void children() throws Exception {
        JsonNode route = body(principalA, post(T + "/routes").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"South\"}"), 201);
        String id = route.get("id").asText();
        String stopId = body(principalA, put(T + "/routes/" + id + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + route.get("version").asLong() + ",\"stops\":["
                        + stop(null, "Bus Stand", "12.9", "77.5", "07:10") + "]}")).get("stops").get(0).get("id").asText();
        JsonNode other = body(principalA, post(T + "/routes").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"East\"}"), 201);
        StudentRef asha = fixture.enrolled(schoolA, "Asha", schoolA.sectionA());
        fixture.enrolled(schoolA, "Bala", schoolA.sectionA());

        MockHttpServletResponse wrong = send(principalA, put(T + "/students/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + other.get("id").asText() + "\",\"stopId\":\"" + stopId + "\"}"));
        assertThat(wrong.getStatus()).isEqualTo(422);
        body(principalA, put(T + "/students/" + asha.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + id + "\",\"stopId\":\"" + stopId + "\"}"));

        JsonNode list = body(principalA, get(T + "/students").param("sectionId", schoolA.sectionA().id().toString()));
        assertThat(list).hasSize(2);
        JsonNode first = list.get(0);
        assertThat(first.get("name").asText()).startsWith("Asha");
        assertThat(first.get("routeName").asText()).isEqualTo("South");
        assertThat(first.get("stopName").asText()).isEqualTo("Bus Stand");
        assertThat(list.get(1).has("routeName") && !list.get(1).get("routeName").isNull()).as("Bala doesn't use the bus").isFalse();

        fixture.enrolled(schoolA, "Charan", schoolA.sectionB());
        JsonNode all = body(principalA, get(T + "/students"));
        assertThat(all).as("every class when none is chosen").hasSize(3);
        assertThat(all.get(2).get("name").asText()).startsWith("Charan");
        assertThat(all.get(2).get("sectionName").asText()).isEqualTo("B");

        assertThat(send(principalA, delete(T + "/students/" + asha.uuid())).getStatus()).isEqualTo(204);
        JsonNode after = body(principalA, get(T + "/students").param("sectionId", schoolA.sectionA().id().toString()));
        assertThat(after.get(0).has("routeName") && !after.get(0).get("routeName").isNull()).isFalse();
    }

    @Test
    @DisplayName("the school wall: school B sees and changes none of school A's buses, routes, stops or children")
    void schoolWall() throws Exception {
        JsonNode bus = body(principalA, post(T + "/buses").contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"KA 05\",\"seats\":30}"), 201);
        JsonNode route = body(principalA, post(T + "/routes").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"West\"}"), 201);
        String stopId = body(principalA, put(T + "/routes/" + route.get("id").asText() + "/stops").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":" + route.get("version").asLong() + ",\"stops\":[" + stop(null, "Gate", "12.9", "77.5", null) + "]}"))
                .get("stops").get(0).get("id").asText();

        assertThat(body(principalB, get(T + "/buses"))).isEmpty();
        assertThat(body(principalB, get(T + "/routes"))).isEmpty();
        assertThat(send(principalB, get(T + "/routes/" + route.get("id").asText())).getStatus()).isEqualTo(404);
        assertThat(send(principalB, put(T + "/buses/" + bus.get("id").asText()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"X\",\"seats\":1,\"version\":0}")).getStatus()).isEqualTo(404);
        StudentRef bChild = fixture.enrolled(schoolB, "Farah", schoolB.sectionA());
        assertThat(send(principalB, put(T + "/students/" + bChild.uuid()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"routeId\":\"" + route.get("id").asText() + "\",\"stopId\":\"" + stopId + "\"}")).getStatus()).isEqualTo(404);
        // Two schools may each have bus KA 05 and route West.
        body(principalB, post(T + "/buses").contentType(MediaType.APPLICATION_JSON).content("{\"busNumber\":\"KA 05\",\"seats\":30}"), 201);
        body(principalB, post(T + "/routes").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"West\"}"), 201);
    }

    @Test
    @DisplayName("only transport:manage: off for every admin until the principal turns Transport on; a teacher is refused; read-only blocks changes")
    void accessAndReadOnly() throws Exception {
        assertThat(AdminFeature.PRINCIPAL_TURNS_ON).contains(AdminFeature.TRANSPORT);
        assertThat(AdminFeature.everything()).doesNotContain(AdminFeature.TRANSPORT);
        Long adminA = ready(fixture.adminId(schoolA));
        Long teacherA = ready(fixture.teacher(schoolA, "Tara"));
        assertThat(send(adminA, get(T + "/buses")).getStatus()).isEqualTo(403);
        assertThat(send(teacherA, get(T + "/routes")).getStatus()).isEqualTo(403);

        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        assertThat(send(principalA, get(T + "/buses")).getStatus()).isEqualTo(200);
        MockHttpServletResponse refused = send(principalA, post(T + "/buses").contentType(MediaType.APPLICATION_JSON)
                .content("{\"busNumber\":\"KA 09\",\"seats\":30}"));
        assertThat(refused.getStatus()).isBetween(400, 499);
        assertThat(refused.getContentAsString()).contains("read-only");
    }

    // =====================================================================

    private static String stop(String id, String name, String lat, String lng, String morning) {
        return "{" + (id == null ? "" : "\"id\":\"" + id + "\",") + "\"name\":\"" + name + "\",\"latitude\":" + lat
                + ",\"longitude\":" + lng + (morning == null ? "" : ",\"morningTime\":\"" + morning + "\"") + "}";
    }

    private JsonNode body(Long user, MockHttpServletRequestBuilder request) throws Exception {
        return body(user, request, 200);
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

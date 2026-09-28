package com.schoolmanagement.portal;

import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * What the portal endpoints actually put on the wire.
 *
 * <p>The security matrix proves who gets an answer; these tests read the
 * answers, as JSON, for what must and must not be in them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Portal endpoints")
class PortalControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private ApplicationContext context;

    private PortalWorld world;
    private String mother;
    private String student;
    private String childBase;

    @BeforeAll
    void buildWorld() {
        world = new PortalWorld(context);
        mother = world.token(world.motherUser);
        student = world.token(world.ayeshaUser);
        childBase = "/api/v1/portal/children/" + world.ayesha.uuid();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("a child's profile carries no national id, address, contact details or other guardians")
    void profileFields() throws Exception {
        String raw = raw(childBase, mother, 200);
        JsonNode profile = json.readTree(raw);

        assertThat(profile.get("id").asString()).isEqualTo(world.ayesha.uuid().toString());
        assertThat(profile.get("relationship").asString()).isEqualTo("MOTHER");
        for (String hidden : List.of("nationalId", "address", "phone", "email", "guardians",
                "medicalNotes", "bloodGroup", "user", "userId")) {
            assertThat(profile.has(hidden)).as(hidden).isFalse();
        }
        assertThat(raw).doesNotContain("+923001234567");
    }

    @Test
    @DisplayName("the children list holds only the visible children")
    void childrenList() throws Exception {
        List<String> ids = new ArrayList<>();
        read("/api/v1/portal/children", mother).forEach(child -> ids.add(child.get("id").asString()));
        assertThat(ids).containsExactlyInAnyOrder(world.ayesha.uuid().toString(), world.ella.uuid().toString());
    }

    @Test
    @DisplayName("payments leave out the office's note")
    void paymentFields() throws Exception {
        String raw = raw(childBase + "/payments", mother, 200);
        JsonNode payment = json.readTree(raw).get(0);

        assertThat(payment.get("amount").asString()).isEqualTo("2000.00");
        assertThat(payment.has("notes")).isFalse();
        assertThat(raw).doesNotContain(PortalWorld.OFFICE_NOTE);
    }

    @Test
    @DisplayName("invoices are the child's own bills")
    void invoices() throws Exception {
        JsonNode invoices = read(childBase + "/invoices", mother);
        assertThat(invoices.size()).isPositive();
        invoices.forEach(invoice ->
                assertThat(invoice.get("studentId").asString()).isEqualTo(world.ayesha.uuid().toString()));
    }

    @Test
    @DisplayName("a published result opens; an unpublished one is a 404, for parent and student alike")
    void publicationRule() throws Exception {
        JsonNode result = read(childBase + "/results/" + world.midterm, mother);
        assertThat(result.get("published").asBoolean()).isTrue();
        assertThat(result.get("studentId").asString()).isEqualTo(world.ayesha.uuid().toString());

        assertThat(status(childBase + "/results/" + world.finals, mother)).isEqualTo(404);
        assertThat(status("/api/v1/portal/me/results/" + world.finals, student)).isEqualTo(404);

        List<String> listed = new ArrayList<>();
        read(childBase + "/results", mother).forEach(exam -> listed.add(exam.get("id").asString()));
        assertThat(listed).containsExactly(world.midterm.toString());
    }

    @Test
    @DisplayName("the board shows no draft, no staff notice, and none of its management fields")
    void notices() throws Exception {
        JsonNode board = read("/api/v1/portal/notices", mother);
        List<String> titles = new ArrayList<>();
        board.forEach(notice -> {
            titles.add(notice.get("title").asString());
            assertThat(notice.has("audience")).isFalse();
            assertThat(notice.has("status")).isFalse();
        });

        assertThat(titles).containsExactlyInAnyOrder("N-ALL", "N-PARENTS", "N-GRADE5", "N-SECTION-A");
        assertThat(titles).doesNotContain("N-DRAFT", "N-STAFF", "N-TEACHERS", "N-STUDENTS");
    }

    @Test
    @DisplayName("attendance takes an optional window and keeps the service's own range rules")
    void attendanceWindow() throws Exception {
        JsonNode april = read(childBase + "/attendance?from=2026-04-01&to=2026-04-30", mother);
        assertThat(april.get("absentDays").asInt()).isEqualTo(1);
        assertThat(april.get("from").asString()).isEqualTo("2026-04-01");

        assertThat(status(childBase + "/attendance?from=2026-05-01&to=2026-04-01", mother)).isEqualTo(422);
        assertThat(status(childBase + "/attendance?from=not-a-date", mother)).isEqualTo(400);
    }

    @Test
    @DisplayName("a student's dashboard has no balance; a parent's has one per child")
    void dashboards() throws Exception {
        JsonNode mine = read("/api/v1/portal/dashboard", student);
        assertThat(mine.get("viewer").asString()).isEqualTo("STUDENT");
        assertThat(mine.get("children").get(0).has("balanceDue")).isFalse();

        JsonNode theirs = read("/api/v1/portal/dashboard", mother);
        assertThat(theirs.get("viewer").asString()).isEqualTo("PARENT");
        assertThat(theirs.get("children").size()).isEqualTo(2);
    }

    @Test
    @DisplayName("the timetable is the child's own section's")
    void timetable() throws Exception {
        JsonNode grid = read(childBase + "/timetable", mother);
        assertThat(grid.get("scopeId").asString()).isEqualTo(world.school.sectionA().id().toString());
        assertThat(read("/api/v1/portal/me/timetable", student).get("scopeId").asString())
                .isEqualTo(grid.get("scopeId").asString());
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private JsonNode read(String path, String token) throws Exception {
        return json.readTree(raw(path, token, 200));
    }

    private int status(String path, String token) throws Exception {
        return perform(path, token).getResponse().getStatus();
    }

    private String raw(String path, String token, int expected) throws Exception {
        MvcResult result = perform(path, token);
        assertThat(result.getResponse().getStatus()).as(path).isEqualTo(expected);
        return result.getResponse().getContentAsString();
    }

    private MvcResult perform(String path, String token) throws Exception {
        SecurityContextHolder.clearContext();
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn();
    }
}

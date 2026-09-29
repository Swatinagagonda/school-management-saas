package com.schoolmanagement.portal;

import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Every portal route against every kind of caller, over HTTP.
 *
 * <p>Real signed tokens through the full filter chain: JWT, password-change,
 * tenant, method security, then the resolver. Each cell of the matrix is a
 * request; a test fails on the first cell that answers differently, and says
 * which.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Portal security matrix")
class PortalSecurityMatrixTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private ApplicationContext context;

    private PortalWorld world;
    private String mother;
    private String student;
    private String admin;
    private String teacher;
    private String revoked;
    private String feeless;
    private String otherSchoolParent;

    @BeforeAll
    void buildWorld() {
        world = new PortalWorld(context);
        mother = world.token(world.motherUser);
        student = world.token(world.ayeshaUser);
        admin = world.adminToken(world.school);
        teacher = world.token(world.teacherUser);
        revoked = world.token(world.revokedParentUser);
        feeless = world.token(world.feelessParentUser);
        otherSchoolParent = world.token(world.zaraMotherUser);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // The routes
    // =====================================================================

    private List<String> childRoutes(UUID childId) {
        String base = "/api/v1/portal/children/" + childId;
        return List.of(base, base + "/attendance", base + "/results", base + "/results/" + world.midterm,
                base + "/invoices", base + "/payments", base + "/timetable");
    }

    private List<String> parentRoutes(UUID childId) {
        List<String> routes = new ArrayList<>(childRoutes(childId));
        routes.add("/api/v1/portal/children");
        return routes;
    }

    private List<String> studentRoutes() {
        return List.of("/api/v1/portal/me", "/api/v1/portal/me/attendance", "/api/v1/portal/me/results",
                "/api/v1/portal/me/results/" + world.midterm, "/api/v1/portal/me/timetable");
    }

    private List<String> sharedRoutes() {
        return List.of("/api/v1/portal/dashboard", "/api/v1/portal/notices");
    }

    private List<String> everyPortalRoute() {
        List<String> all = new ArrayList<>(parentRoutes(world.ayesha.uuid()));
        all.addAll(studentRoutes());
        all.addAll(sharedRoutes());
        return all;
    }

    /** Existing staff endpoints a curious portal user might try. */
    private List<String> staffRoutes() {
        UUID ayesha = world.ayesha.uuid();
        return List.of(
                "/api/v1/students", "/api/v1/students/" + ayesha,
                "/api/v1/enrollments/students/" + ayesha,
                "/api/v1/attendance/settings", "/api/v1/attendance/holidays?from=2026-04-01&to=2026-04-30",
                "/api/v1/attendance/summary/" + ayesha + "?from=2026-04-01&to=2026-04-30",
                "/api/v1/notices/board", "/api/v1/notices",
                "/api/v1/exams", "/api/v1/exams/" + world.midterm,
                "/api/v1/results/exams/" + world.midterm + "/students/" + ayesha,
                "/api/v1/results/exams/" + world.midterm + "/sections/" + world.school.sectionA().id(),
                "/api/v1/fees/heads", "/api/v1/fees/invoices",
                "/api/v1/finance/payments", "/api/v1/finance/payments/students/" + ayesha,
                "/api/v1/staff", "/api/v1/academics/classes", "/api/v1/academics/sessions",
                "/api/v1/campuses", "/api/v1/settings/school", "/api/v1/timetable/period-slots",
                "/api/v1/dashboard/admin", "/api/v1/reports",
                "/api/v1/portal-accounts/students/" + ayesha,
                // STEP 1 additions: parent lookup and grading presets are staff tools.
                "/api/v1/students/guardian-matches?phone=9876543210",
                "/api/v1/exams/grade-bands/presets", "/api/v1/fees/structures",
                // STEP 2B: a student's photo is staff-only until the portal gets its own route.
                "/api/v1/students/" + ayesha + "/photo");
    }

    // =====================================================================
    // Parents
    // =====================================================================

    @Nested
    @DisplayName("a parent")
    class Parents {

        @Test
        @DisplayName("reads every route for their own child")
        void ownChild() throws Exception {
            expectAll(mother, parentRoutes(world.ayesha.uuid()), 200, null);
            expectAll(mother, sharedRoutes(), 200, null);
        }

        @Test
        @DisplayName("gets one identical 404 for another family's, a switched-off, an archived, another school's or no child")
        void identicalNotFound() throws Exception {
            Map<String, UUID> refused = new LinkedHashMap<>();
            refused.put("other family", world.cyrus.uuid());
            refused.put("access off", world.bilal.uuid());
            refused.put("archived", world.dania.uuid());
            refused.put("other school", world.zara.uuid());
            refused.put("nonexistent", UUID.randomUUID());

            for (Map.Entry<String, UUID> child : refused.entrySet()) {
                for (String route : childRoutes(child.getValue())) {
                    Reply reply = call(route, mother);
                    String cell = child.getKey() + " " + route;
                    assertThat(reply.status()).as(cell).isEqualTo(404);
                    assertThat(reply.error()).as(cell).isEqualTo("RESOURCE_NOT_FOUND");
                    assertThat(reply.message()).as(cell).isEqualTo("Child not found: " + child.getValue());
                }
            }
        }

        @Test
        @DisplayName("cannot use the student routes")
        void noStudentRoutes() throws Exception {
            expectAll(mother, studentRoutes(), 403, "ACCESS_DENIED");
        }

        @Test
        @DisplayName("gains nothing on the staff API")
        void noStaffApi() throws Exception {
            expectAll(mother, staffRoutes(), 403, null);
        }

        @Test
        @DisplayName("in another school reaches only their own child")
        void otherSchool() throws Exception {
            expectAll(otherSchoolParent, childRoutes(world.ayesha.uuid()), 404, "RESOURCE_NOT_FOUND");
            expectAll(otherSchoolParent, childRoutes(world.zara.uuid()).subList(0, 3), 200, null);
        }

        @Test
        @DisplayName("without portal:fees reads the child but not their fees")
        void feesGate() throws Exception {
            String base = "/api/v1/portal/children/" + world.cyrus.uuid();
            expectAll(feeless, List.of(base, base + "/attendance", base + "/results"), 200, null);
            expectAll(feeless, List.of(base + "/invoices", base + "/payments"), 403, "ACCESS_DENIED");
        }

        @Test
        @DisplayName("whose login was revoked is refused everywhere")
        void revoked() throws Exception {
            expectAll(revoked, parentRoutes(world.cyrus.uuid()), 401, "TOKEN_INVALID");
        }
    }

    // =====================================================================
    // Students
    // =====================================================================

    @Nested
    @DisplayName("a student")
    class Students {

        @Test
        @DisplayName("reads every route about themselves")
        void ownData() throws Exception {
            expectAll(student, studentRoutes(), 200, null);
            expectAll(student, sharedRoutes(), 200, null);
        }

        @Test
        @DisplayName("cannot use the parent routes, for themselves, a sibling or anyone")
        void noParentRoutes() throws Exception {
            expectAll(student, parentRoutes(world.ayesha.uuid()), 403, "ACCESS_DENIED");
            expectAll(student, childRoutes(world.cyrus.uuid()), 403, "ACCESS_DENIED");
        }

        @Test
        @DisplayName("cannot name another student: there is nowhere to put the id")
        void noIdToSupply() throws Exception {
            Reply withParam = call("/api/v1/portal/me?studentId=" + world.cyrus.uuid(), student);
            assertThat(withParam.status()).isEqualTo(200);
            assertThat(withParam.body().get("id").asString()).isEqualTo(world.ayesha.uuid().toString());

            assertThat(call("/api/v1/portal/me/" + world.cyrus.uuid(), student).status()).isEqualTo(404);
            assertThat(call("/api/v1/portal/me/attendance?studentId=" + world.cyrus.uuid(), student)
                    .body().get("studentId").asString()).isEqualTo(world.ayesha.uuid().toString());
        }

        @Test
        @DisplayName("sees no fees, by any route")
        void noFees() throws Exception {
            String base = "/api/v1/portal/children/" + world.ayesha.uuid();
            expectAll(student, List.of(base + "/invoices", base + "/payments"), 403, "ACCESS_DENIED");
            expectAll(student, List.of("/api/v1/fees/invoices", "/api/v1/finance/payments/students/"
                    + world.ayesha.uuid()), 403, "ACCESS_DENIED");
        }

        @Test
        @DisplayName("gains nothing on the staff API")
        void noStaffApi() throws Exception {
            expectAll(student, staffRoutes(), 403, null);
        }
    }

    // =====================================================================
    // Everyone else
    // =====================================================================

    @Nested
    @DisplayName("everyone else")
    class Others {

        @Test
        @DisplayName("staff tokens, even the administrator's, cannot read the portal")
        void staff() throws Exception {
            expectAll(admin, everyPortalRoute(), 403, "ACCESS_DENIED");
            expectAll(teacher, everyPortalRoute(), 403, "ACCESS_DENIED");
        }

        @Test
        @DisplayName("unauthenticated requests are 401 everywhere")
        void unauthenticated() throws Exception {
            expectAll(null, everyPortalRoute(), 401, "TOKEN_INVALID");
        }

        @Test
        @DisplayName("a forged token naming another school is refused")
        void forgedSchool() throws Exception {
            var user = world.principal(world.school, world.motherUser);
            String forged = context.getBean(com.schoolmanagement.security.jwt.JwtService.class)
                    .issueAccessToken(user.getId(), user.getUuid(), world.other.id(), user.getRoles());
            expectAll(forged, parentRoutes(world.zara.uuid()), 401, "TOKEN_INVALID");
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private record Reply(int status, JsonNode body) {
        String error() {
            return body == null || body.get("error") == null ? null : body.get("error").asString();
        }

        String message() {
            return body == null || body.get("message") == null ? null : body.get("message").asString();
        }
    }

    private void expectAll(String token, List<String> routes, int status, String error) throws Exception {
        for (String route : routes) {
            Reply reply = call(route, token);
            assertThat(reply.status()).as(route).isEqualTo(status);
            if (error != null) {
                assertThat(reply.error()).as(route).isEqualTo(error);
            }
        }
    }

    private Reply call(String path, String token) throws Exception {
        SecurityContextHolder.clearContext();
        var request = get(path);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        MvcResult result = mvc.perform(request).andReturn();
        String content = result.getResponse().getContentAsString();
        return new Reply(result.getResponse().getStatus(), content.isBlank() ? null : json.readTree(content));
    }
}

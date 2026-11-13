package com.schoolmanagement.portal;

import com.schoolmanagement.common.storage.TestImages;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.student.StudentService;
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
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Photos in the portal and the top bar: a parent sees a child's photo only
 * through their own link, a student their own, and anyone signed in only
 * their own on /me/photo. The portal's profile and dashboard carry the
 * versioned address.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Photos in the portal and the top bar")
class PortalPhotoTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private ApplicationContext context;
    @Autowired private StudentService students;
    @Autowired private StaffService staffService;
    @Autowired private StaffRepository staffRepository;

    private PortalWorld world;
    private String mother;
    private String father;
    private String student;
    private String teacher;
    private String otherSchoolMother;
    private static final byte[] SQUARE = TestImages.png(64, 64);

    @BeforeAll
    void buildWorld() {
        world = new PortalWorld(context);
        mother = world.token(world.motherUser);
        father = world.token(world.fatherUser);
        student = world.token(world.ayeshaUser);
        teacher = world.token(world.teacherUser);
        otherSchoolMother = world.token(world.zaraMotherUser);
        world.fixture.as(world.school, () -> students.uploadPhoto(world.ayesha.uuid(), SQUARE));
        UUID sana = world.fixture.as(world.school, () -> staffRepository.findByUserId(world.teacherUser).orElseThrow().getUuid());
        world.fixture.as(world.school, () -> staffService.uploadPhoto(sana, TestImages.png(40, 80)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private String child(UUID id) {
        return "/api/v1/portal/children/" + id;
    }

    @Test
    @DisplayName("a parent gets their child's photo, from the versioned address the profile and dashboard give")
    void parentSeesTheirChild() throws Exception {
        String photoUrl = json.readTree(raw(child(world.ayesha.uuid()), mother, 200)).get("photoUrl").asString();
        assertThat(photoUrl).startsWith("/portal/children/" + world.ayesha.uuid() + "/photo?v=");
        assertThat(json.readTree(raw("/api/v1/portal/dashboard", mother, 200)).toString()).contains(photoUrl);

        MvcResult photo = perform("/api/v1" + photoUrl, mother);
        assertThat(photo.getResponse().getStatus()).isEqualTo(200);
        assertThat(photo.getResponse().getContentType()).startsWith("image/");
        assertThat(photo.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("private");
        // A child with no photo: none given, and none served.
        // Empty fields are left out of the response.
        assertThat(json.readTree(raw(child(world.ella.uuid()), mother, 200)).has("photoUrl")).isFalse();
        raw(child(world.ella.uuid()) + "/photo", mother, 404);
    }

    @Test
    @DisplayName("never another family's child, a child since removed, or another school's: not found")
    void onlyThroughTheirOwnLink() throws Exception {
        raw(child(world.ayesha.uuid()) + "/photo", father, 404);
        // Linked once, but Dania has since been removed from the school.
        raw(child(world.dania.uuid()) + "/photo", mother, 404);
        raw(child(world.ayesha.uuid()) + "/photo", otherSchoolMother, 404);
        // Staff use the office's own photo route, not the portal's.
        raw(child(world.ayesha.uuid()) + "/photo", teacher, 403);
    }

    @Test
    @DisplayName("a student gets their own photo through /portal/me")
    void studentSeesTheirOwn() throws Exception {
        String photoUrl = json.readTree(raw("/api/v1/portal/me", student, 200)).get("photoUrl").asString();
        assertThat(photoUrl).startsWith("/portal/me/photo?v=");
        raw("/api/v1" + photoUrl, student, 200);
        raw("/api/v1/portal/me/photo", mother, 403);
    }

    @Test
    @DisplayName("the top bar's /me/photo is only ever the caller's own: a teacher's staff photo, a student's, a parent's none")
    void myOwnPhoto() throws Exception {
        MvcResult mine = perform("/api/v1/me/photo", teacher);
        assertThat(mine.getResponse().getStatus()).isEqualTo(200);
        assertThat(mine.getResponse().getContentType()).startsWith("image/");
        raw("/api/v1/me/photo", student, 200);
        // A parent has no staff or student photo of their own: "no content", not an error (2026-11-13).
        raw("/api/v1/me/photo", mother, 204);
        // Signed out: refused.
        SecurityContextHolder.clearContext();
        assertThat(mvc.perform(get("/api/v1/me/photo")).andReturn().getResponse().getStatus()).isEqualTo(401);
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

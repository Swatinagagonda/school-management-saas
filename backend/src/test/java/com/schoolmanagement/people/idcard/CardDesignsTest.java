package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.idcard.BuiltInDesigns.Kind;
import com.schoolmanagement.people.idcard.CardDesignsService.DesignSummary;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ID cards › Design, step A (owner, 2026-11-30): ready-made designs, copies, blank cards, the design that prints,
 * previews and "Try print". Classic stays the default, so cards print as before until a school chooses.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID card designs")
class CardDesignsTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};

    @Autowired private ApplicationContext context;
    @Autowired private CardDesignsService designs;
    @Autowired private IdCardService cards;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef school;
    private StudentRef asha;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Card designs");
        asha = fixture.enrolled(school, "Asha", school.sectionA());
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("every school starts with Classic, Modern upright and Modern sideways, and Classic prints")
    void readyMade() {
        for (Kind kind : Kind.values()) {
            List<DesignSummary> list = as(() -> designs.list(kind));
            assertThat(list).extracting(DesignSummary::name)
                    .containsExactly("Classic", "Modern (upright)", "Modern (sideways)");
            assertThat(list).filteredOn(DesignSummary::isDefault).singleElement()
                    .satisfies(d -> assertThat(d.classic()).isTrue());
            assertThat(list.get(2).portrait()).isFalse();
            assertThat(list.get(1).twoSided()).isTrue();
        }
    }

    @Test
    @DisplayName("a copy can be made the printing design: student cards then print in it, front and back")
    void copyAndPrint() throws IOException {
        DesignSummary copy = as(() -> designs.copy(Kind.STUDENT, "builtin-modern-upright"));
        assertThat(copy.name()).isEqualTo("Modern (upright) (copy)");
        assertThat(copy.builtIn()).isFalse();

        List<DesignSummary> after = as(() -> designs.makeDefault(Kind.STUDENT, copy.id()));
        assertThat(after).filteredOn(DesignSummary::isDefault).singleElement()
                .satisfies(d -> assertThat(d.id()).isEqualTo(copy.id()));

        byte[] pdf = as(() -> cards.forStudent(asha.uuid()).pdf());
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).as("a sheet of fronts and a sheet of backs").isEqualTo(2);
        }
        assertThat(as(() -> cards.previewForStudent(asha.uuid()).png())).startsWith(PNG);
        // Staff cards were not changed: Classic still prints for them.
        assertThat(as(() -> designs.list(Kind.STAFF))).filteredOn(DesignSummary::isDefault).singleElement()
                .satisfies(d -> assertThat(d.classic()).isTrue());
    }

    @Test
    @DisplayName("deleting the printing design brings Classic back; a ready-made design cannot be deleted")
    void deleteFallsBack() {
        DesignSummary copy = as(() -> designs.copy(Kind.STAFF, "builtin-modern-sideways"));
        as(() -> designs.makeDefault(Kind.STAFF, copy.id()));
        List<DesignSummary> after = as(() -> designs.delete(Kind.STAFF, copy.id()));
        assertThat(after).extracting(DesignSummary::id).doesNotContain(copy.id());
        assertThat(after).filteredOn(DesignSummary::isDefault).singleElement()
                .satisfies(d -> assertThat(d.classic()).isTrue());
        assertThatThrownBy(() -> as(() -> designs.delete(Kind.STAFF, "builtin-modern-upright")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("Classic is changed on its own page, so it is not copied; blank cards come both ways up")
    void classicAndBlank() {
        assertThatThrownBy(() -> as(() -> designs.copy(Kind.STUDENT, BuiltInDesigns.CLASSIC)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(as(() -> designs.blank(Kind.STUDENT, true)).portrait()).isTrue();
        DesignSummary sideways = as(() -> designs.blank(Kind.STUDENT, false));
        assertThat(sideways.portrait()).isFalse();
        assertThat(sideways.twoSided()).isFalse();
    }

    @Test
    @DisplayName("every ready-made design previews on both sides and tries a print, for students and staff")
    void previewsAndTryPrint() {
        for (Kind kind : Kind.values()) {
            for (DesignSummary d : as(() -> designs.list(kind))) {
                assertThat(as(() -> designs.preview(kind, d.id(), IdCardLayoutPdf.Side.FRONT).png())).startsWith(PNG);
                if (d.twoSided()) {
                    assertThat(as(() -> designs.preview(kind, d.id(), IdCardLayoutPdf.Side.BACK).png())).startsWith(PNG);
                }
                assertThat(as(() -> designs.tryPrint(kind, d.id()).pdf())).startsWith("%PDF".getBytes());
            }
        }
        assertThatThrownBy(() -> as(() -> designs.preview(Kind.STUDENT, BuiltInDesigns.CLASSIC, IdCardLayoutPdf.Side.BACK)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("another school sees none of this school's designs")
    void perSchool() {
        DesignSummary copy = as(() -> designs.copy(Kind.STUDENT, "builtin-modern-upright"));
        SchoolRef other = fixture.school("Other school");
        List<DesignSummary> theirs = TenantContext.runAs(other.id(), () -> tx.execute(s -> designs.list(Kind.STUDENT)));
        assertThat(theirs).extracting(DesignSummary::id).doesNotContain(copy.id()).hasSize(3);
    }

    @Test
    @DisplayName("on the server: a teacher cannot see designs; the principal can look but not change them")
    void byRole() throws Exception {
        Long teacher = fixture.teacher(school, "Sana");
        Long principal = fixture.accountWithRoles(school);
        fixture.addSystemRole(school, principal, "PRINCIPAL");
        for (Long id : List.of(teacher, principal)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
        mvc.perform(get("/api/v1/id-card-designs").param("kind", "STUDENT").header("Authorization", token(teacher)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/id-card-designs").param("kind", "STUDENT").header("Authorization", token(principal)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/id-card-designs/builtin-modern-upright/copy").param("kind", "STUDENT")
                        .header("Authorization", token(principal)))
                .andExpect(status().isForbidden());
    }

    // =====================================================================

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private String token(Long userId) {
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findById(userId).orElseThrow()));
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}

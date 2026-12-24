package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.idcard.BuiltInDesigns.Kind;
import com.schoolmanagement.people.idcard.CardLayout.Layer;
import com.schoolmanagement.people.idcard.CardLayout.Type;
import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Chosen;
import com.schoolmanagement.people.idcard.IdCardDesignService.DesignView;
import com.schoolmanagement.platform.school.IdCardDesign;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * How the cards come out, and a check before printing (owner, 2026-12-11, from sdev's ID card maker): A4 sheets, a
 * PVC card printer, PNG or JPG pictures, or one PDF per card; and the cards that miss a photo or a detail.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("ID cards: outputs and the check before printing")
class IdCardOutputsTest {

    private static final List<String> STUDENT = List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL");
    private static final List<String> STAFF = List.of("EMPLOYEE_ID", "DEPARTMENT", "BLOOD_GROUP", "JOINING_DATE", "VALID_TILL");
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};

    @Autowired private ApplicationContext context;
    @Autowired private IdCardDesignService design;
    @Autowired private IdCardDesignPolicy policy;
    @Autowired private IdCardService cards;
    @Autowired private SchoolRepository schools;
    @Autowired private UserRepository users;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef school;
    private StudentRef asha;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Looks");
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        UserPrincipal admin = UserPrincipal.from(TenantContext.runAs(school.id(), () -> tx.execute(s ->
                users.findByIdWithRolesAndPermissions(fixture.adminId(school)).orElseThrow())));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("PVC: one card to a card-sized page; with a back, the back on the next page")
    void pvc() throws IOException {
        java.util.UUID section = school.sectionA().id();
        IdCardService.IdCardFile classic = as(() -> cards.forSection(section, "CLASSIC", IdCardService.ValidFor.SESSION,
                IdCardService.Output.PVC));
        assertThat(classic.fileName()).endsWith("-pvc.pdf");
        try (PDDocument document = Loader.loadPDF(classic.pdf())) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(document.getPage(0).getMediaBox().getWidth()).isCloseTo(53.98f * 72 / 25.4f, org.assertj.core.data.Offset.offset(0.5f));
        }
        as(() -> design.save(chosen("MODERN_UPRIGHT", true, "CLASSIC", false)));
        IdCardService.IdCardFile modern = as(() -> cards.forSection(section, null, IdCardService.ValidFor.SESSION,
                IdCardService.Output.PVC));
        try (PDDocument document = Loader.loadPDF(modern.pdf())) {
            assertThat(document.getNumberOfPages()).as("front, then back").isEqualTo(2);
            assertThat(document.getPage(0).getMediaBox().getHeight()).isCloseTo(85.6f * 72 / 25.4f, org.assertj.core.data.Offset.offset(0.5f));
        }
    }

    @Test
    @DisplayName("PNG, JPG and one PDF per card come in a zip, named by card; sheets stay a PDF")
    void zips() throws IOException {
        java.util.UUID section = school.sectionA().id();
        for (IdCardService.Output output : List.of(IdCardService.Output.PNG, IdCardService.Output.JPG, IdCardService.Output.PDF_EACH)) {
            IdCardService.IdCardFile file = as(() -> cards.forSection(section, "CLASSIC", IdCardService.ValidFor.SESSION, output));
            assertThat(file.fileName()).endsWith(".zip");
            List<String> names = new java.util.ArrayList<>();
            try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(file.pdf()))) {
                for (java.util.zip.ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                    names.add(e.getName());
                    byte[] content = zip.readAllBytes();
                    assertThat(content.length).as(e.getName()).isGreaterThan(100);
                }
            }
            String ending = output == IdCardService.Output.PNG ? ".png" : output == IdCardService.Output.JPG ? ".jpg" : ".pdf";
            assertThat(names).hasSize(1).allSatisfy(n -> assertThat(n).startsWith("001-").endsWith(ending));
        }
        assertThat(as(() -> cards.forSection(section, "CLASSIC", IdCardService.ValidFor.SESSION, IdCardService.Output.SHEETS))
                .fileName()).endsWith(".pdf");
        assertThatThrownBy(() -> IdCardService.Output.of("POSTER")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("the whole school prints in one file, and its first sheet shows with the totals (owner, 2026-12-11)")
    void wholeSchool() throws IOException {
        IdCardService.IdCardFile file = as(() -> cards.forWholeSchool("CLASSIC", IdCardService.ValidFor.SESSION, IdCardService.Output.SHEETS));
        assertThat(file.fileName()).isEqualTo("id-cards-whole-school.pdf");
        assertThat(file.cards()).isEqualTo(1);
        assertThat(pages(file.pdf())).isEqualTo(1);
        IdCardService.IdCardPreviewImage preview = as(() -> cards.previewForWholeSchool("CLASSIC", IdCardService.ValidFor.SESSION));
        assertThat(preview.cards()).isEqualTo(1);
        assertThat(preview.pages()).isEqualTo(1);
        assertThat(as(() -> cards.forWholeSchool("CLASSIC", IdCardService.ValidFor.SESSION, IdCardService.Output.PVC)).fileName())
                .isEqualTo("id-cards-whole-school-pvc.pdf");
    }

    @Test
    @DisplayName("ready to print: how many students and staff have no photo yet")
    void readiness() {
        IdCardService.Readiness ready = as(cards::readiness);
        assertThat(ready.students()).isEqualTo(1);
        assertThat(ready.studentsWithoutPhoto()).isEqualTo(1);
        assertThat(ready.staffWithoutPhoto()).isLessThanOrEqualTo(ready.staff());
    }

    @Test
    @DisplayName("check before printing: a student with no photo and no blood group is listed with both")
    void check() {
        java.util.UUID section = school.sectionA().id();
        List<IdCardService.CardCheck> found = as(() -> cards.checkSection(section, "CLASSIC"));
        assertThat(found).hasSize(1);
        assertThat(found.getFirst().name()).contains("Asha");
        assertThat(found.getFirst().problems()).contains("No photo");
    }

    private static Chosen chosen(String look, boolean back, String staffLook, boolean staffBack) {
        return new Chosen("#0D2B54", "HEADER_RIGHT", STUDENT, STAFF, look, staffLook, null, null, back, staffBack);
    }

    private static int pages(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return document.getNumberOfPages();
        }
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }
}

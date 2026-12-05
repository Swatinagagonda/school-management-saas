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
 * The simple Design page (owner, 2026-11-30): a look for student cards and one for staff cards, each with its own
 * colour, logo corner, details and back side. Classic stays until a school saves something else; student cards
 * never carry a QR code or barcode.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("ID card looks")
class IdCardLooksTest {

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
    @DisplayName("never changed: Classic for both, front only, one colour and logo corner")
    void classicByDefault() throws IOException {
        DesignView view = as(design::get);
        assertThat(view.look()).isEqualTo("CLASSIC");
        assertThat(view.staffLook()).isEqualTo("CLASSIC");
        assertThat(view.back()).isFalse();
        assertThat(view.staffBrandColour()).isEqualTo(view.brandColour());
        assertThat(view.choices().looks()).containsExactly("CLASSIC", "MODERN_UPRIGHT", "MODERN_SIDEWAYS", "OWN_PICTURE");
        assertThat(pages(as(() -> cards.forStudent(asha.uuid()).pdf()))).isEqualTo(1);
    }

    @Test
    @DisplayName("Modern upright with a back: student cards print a sheet of fronts and a sheet of backs")
    void modernWithBack() throws IOException {
        DesignView saved = as(() -> design.save(chosen("MODERN_UPRIGHT", true, "CLASSIC", false)));
        assertThat(saved.look()).isEqualTo("MODERN_UPRIGHT");
        assertThat(saved.back()).isTrue();
        assertThat(saved.isDefault()).isFalse();
        assertThat(pages(as(() -> cards.forStudent(asha.uuid()).pdf()))).isEqualTo(2);
        assertThat(as(() -> cards.previewForStudent(asha.uuid()).png())).startsWith(PNG);
    }

    @Test
    @DisplayName("Classic prints on the front only: a back with Classic is refused")
    void classicHasNoBack() {
        assertThatThrownBy(() -> as(() -> design.save(chosen("CLASSIC", true, "CLASSIC", false))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("front only");
        assertThatThrownBy(() -> as(() -> design.preview(chosen("CLASSIC", false, "CLASSIC", false), Kind.STUDENT, null,
                IdCardLayoutPdf.Side.BACK))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("student cards never get a QR code or barcode; the staff back has the QR code")
    void qrOnlyOnStaff() {
        Chosen both = chosen("MODERN_SIDEWAYS", true, "MODERN_SIDEWAYS", true);
        for (Kind kind : Kind.values()) {
            CardLayout layout = policy.layout(policy.check(null, both), kind);
            List<Type> types = java.util.stream.Stream.concat(layout.front().stream(), layout.back().stream())
                    .map(Layer::type).toList();
            if (kind == Kind.STUDENT) {
                assertThat(types).doesNotContain(Type.QR, Type.BARCODE);
            } else {
                assertThat(types).contains(Type.QR).doesNotContain(Type.BARCODE);
            }
        }
    }

    @Test
    @DisplayName("staff cards keep their own look, colour, logo corner and details")
    void staffApart() {
        Chosen chosen = new Chosen("#0D2B54", "HEADER_RIGHT", STUDENT, List.of("EMPLOYEE_ID"), "MODERN_UPRIGHT",
                "MODERN_SIDEWAYS", "#1E6B3A", "HEADER_LEFT", false, true);
        DesignView saved = as(() -> design.save(chosen));
        assertThat(saved.staffLook()).isEqualTo("MODERN_SIDEWAYS");
        assertThat(saved.staffBrandColour()).isEqualTo("#1E6B3A");
        assertThat(saved.staffLogoPosition()).isEqualTo("HEADER_LEFT");
        assertThat(saved.staffFields()).containsExactly("EMPLOYEE_ID");
        assertThat(saved.brandColour()).isEqualTo("#0D2B54");
        CardLayout staff = policy.layout(policy.check(null, chosen), Kind.STAFF);
        assertThat(staff.portrait()).isFalse();
        assertThat(staff.front().getFirst().fill()).isEqualTo("#1E6B3A");
        assertThat(as(() -> design.preview(chosen, Kind.STAFF, null, IdCardLayoutPdf.Side.BACK).png())).startsWith(PNG);
        assertThat(as(() -> design.tryPrint(chosen, Kind.STAFF))).startsWith("%PDF".getBytes());
    }

    @Test
    @DisplayName("a design saved before the looks still reads as Classic, front only")
    void oldSavedDesign() {
        TenantContext.runAs(school.id(), () -> tx.executeWithoutResult(s -> {
            var row = schools.findById(school.id()).orElseThrow();
            row.setIdCardDesign(new IdCardDesign("#7A1F2B", "HEADER_LEFT", STUDENT, STAFF, null, "Someone", Instant.now()));
            schools.save(row);
        }));
        DesignView view = as(design::get);
        assertThat(view.look()).isEqualTo("CLASSIC");
        assertThat(view.back()).isFalse();
        assertThat(view.staffBrandColour()).isEqualTo("#7A1F2B");
        assertThat(view.staffLogoPosition()).isEqualTo("HEADER_LEFT");
    }

    @Test
    @DisplayName("the Print tab's look: the saved one by default, another for one print, a bad one refused")
    void lookPickedForOnePrint() throws IOException {
        assertThat(as(cards::savedLooks)).isEqualTo(new IdCardService.SavedLooks("CLASSIC", "CLASSIC", false, false, java.util.List.of(), null, null));
        as(() -> design.save(chosen("MODERN_UPRIGHT", true, "CLASSIC", false)));
        assertThat(as(cards::savedLooks).student()).isEqualTo("MODERN_UPRIGHT");

        java.util.UUID section = school.sectionA().id();
        // The saved look prints fronts and backs.
        assertThat(pages(as(() -> cards.forSection(section).pdf()))).isEqualTo(2);
        // Classic picked for this print: the front only, and nothing saved changes.
        assertThat(pages(as(() -> cards.forSection(section, "CLASSIC").pdf()))).isEqualTo(1);
        assertThat(as(design::get).look()).isEqualTo("MODERN_UPRIGHT");
        // Modern sideways picked: still with the saved back.
        assertThat(pages(as(() -> cards.forSection(section, "MODERN_SIDEWAYS").pdf()))).isEqualTo(2);
        assertThat(as(() -> cards.previewForSection(section, "MODERN_SIDEWAYS").png())).startsWith(PNG);
        assertThatThrownBy(() -> as(() -> cards.forSection(section, "FANCY")))
                .isInstanceOf(BusinessRuleException.class);
    }

    // =====================================================================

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

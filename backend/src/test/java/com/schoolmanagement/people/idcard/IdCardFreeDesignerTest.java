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
 * The free card designer (owner, 2026-12-11, "ok all", like sdev's ID card maker): a card drawn by hand prints exactly
 * as placed, turned, slanted, underlined and in its own fonts, with icons; it is checked first, and a student's card
 * never carries a QR code or barcode.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("ID cards: the free designer")
class IdCardFreeDesignerTest {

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

    private static final IdCardPdf.School SCHOOL = new IdCardPdf.School("Greenfield Public School", null, null, null,
            null, "2026-2027", null);

    private static CardLayout.Layer text(String id, String words, double rotation, boolean italic, boolean underline, String font) {
        return new CardLayout.Layer(id, CardLayout.Type.TEXT, "Text", 5, 10, 40, 8, words, null, null, null, 0, 0, 9,
                "#7A1F2B", true, "CENTER", null, false, false, rotation, italic, underline, font, null);
    }

    private static CardLayout.Layer of(CardLayout.Type type, String icon) {
        return new CardLayout.Layer("i" + type, type, type.name(), 5, 30, 12, 12, null, null, "#0D2B54", null, 0, 0, 0,
                null, false, null, null, false, false, 0, false, false, null, icon);
    }

    private static CardLayout card(List<CardLayout.Layer> front) {
        return new CardLayout(CardLayout.SHORT, CardLayout.LONG, 3, "#FFFFFF", front, null, "NOTO_SANS");
    }

    @Test
    @DisplayName("a card drawn by hand prints: turned, italic, underlined serif text and every icon")
    void prints() throws IOException {
        List<CardLayout.Layer> front = new java.util.ArrayList<>(List.of(text("t1", "Learn and grow", 30, true, true, "NOTO_SERIF")));
        for (String icon : IdCardStylePolicy.ICONS) {
            front.add(of(CardLayout.Type.ICON, icon));
        }
        CardLayout checked = IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT, card(front));
        byte[] pdf = IdCardLayoutPdf.single(checked, SCHOOL, new IdCardPdf.Card("Asha Rao", "Grade 5 – A", "1", "O+", null),
                IdCardLayoutPdf.Side.FRONT);
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(document)).contains("Learn and grow");
        }
    }

    @Test
    @DisplayName("checked first: card size, the kinds of item, details for this kind of card, and no QR or barcode on a student's card")
    void checked() {
        assertThatThrownBy(() -> IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT, card(List.of(of(CardLayout.Type.QR, null)))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("never carry a QR code");
        assertThatThrownBy(() -> IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT, card(List.of(of(CardLayout.Type.BARCODE, null)))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("never carry a QR code");
        IdCardStylePolicy.free(BuiltInDesigns.Kind.STAFF, card(List.of(of(CardLayout.Type.QR, null))));
        assertThatThrownBy(() -> IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT,
                new CardLayout(100, 60, 3, "#FFFFFF", List.of(), null, "NOTO_SANS")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("bank-card size");
        CardLayout.Layer designation = BuiltInDesigns.field("D", CardLayout.Field.DESIGNATION, 3, 3, 30, 5, 8, "#111111", false, "LEFT");
        assertThatThrownBy(() -> IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT, card(List.of(designation))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("not on a student's card");
        assertThatThrownBy(() -> IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT, card(List.of(of(CardLayout.Type.ICON, "ROCKET")))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("icons offered");
        assertThatThrownBy(() -> IdCardStylePolicy.free(BuiltInDesigns.Kind.STUDENT, card(List.of(text("t", "x", 0, false, false, "COMIC")))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("fonts offered");
    }

    @Test
    @DisplayName("where the designer starts: a Modern design in the school's choices, or a blank card with the photo and the name; never Classic")
    void starter() {
        CardLayout modern = as(() -> cards.starter(Kind.STUDENT, "MODERN_SIDEWAYS"));
        assertThat(modern.widthMm()).isGreaterThan(modern.heightMm());
        assertThat(modern.front()).isNotEmpty();
        CardLayout blank = as(() -> cards.starter(Kind.STUDENT, "BLANK_UPRIGHT"));
        assertThat(blank.front()).extracting(CardLayout.Layer::type).containsExactly(CardLayout.Type.PHOTO, CardLayout.Type.FIELD);
        assertThatThrownBy(() -> as(() -> cards.starter(Kind.STUDENT, "CLASSIC"))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("a style drawn by hand prints for a section exactly as placed")
    void printsForSection() throws IOException {
        CardLayout layout = card(List.of(text("t1", "Prize day", 15, true, false, null),
                BuiltInDesigns.field("Name", CardLayout.Field.NAME, 3, 52, 48, 7, 11, "#111827", true, "CENTER")));
        IdCardStyleOptions options = new IdCardStyleOptions(null, null, null, null, null, null, null, List.of("CLASS_SECTION"),
                null, null, null, null, null, null, null, null, null, null, false, null, null, null, null, null, null, null, layout);
        String id = as(() -> context.getBean(IdCardStyleService.class).create(Kind.STUDENT, "By hand", options)).id().toString();
        byte[] pdf = as(() -> cards.forSection(school.sectionA().id(), "STYLE:" + id).pdf());
        try (PDDocument document = Loader.loadPDF(pdf)) {
            String words = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            assertThat(words).contains("Prize day").contains("Asha");
        }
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

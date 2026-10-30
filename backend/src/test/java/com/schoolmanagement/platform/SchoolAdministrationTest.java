package com.schoolmanagement.platform;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.dashboard.DashboardService;
import com.schoolmanagement.dashboard.dto.DashboardResponse;
import com.schoolmanagement.platform.campus.CampusResponse;
import com.schoolmanagement.platform.campus.CampusService;
import com.schoolmanagement.platform.campus.dto.CampusRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolAdminService;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.dto.SchoolSettingsDto;
import com.schoolmanagement.platform.school.dto.UpdateSchoolRequest;
import com.schoolmanagement.platform.session.AcademicSessionService;
import com.schoolmanagement.platform.session.dto.AcademicSessionRequest;
import com.schoolmanagement.platform.session.dto.AcademicSessionResponse;
import com.schoolmanagement.tenant.TenantContext;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.common.storage.TestImages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * School administration: profile, campuses, sessions and the dashboard.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario needs its own transaction with the tenant
 * already set. A test-wide transaction would pin everything to whichever
 * tenant happened to be current first.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("School administration")
class SchoolAdministrationTest {

    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private SchoolAdminService schoolAdminService;
    @Autowired private com.schoolmanagement.common.storage.FileStorage fileStorage;
    @Autowired private CampusService campusService;
    @Autowired private AcademicSessionService sessionService;
    @Autowired private DashboardService dashboardService;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @BeforeEach
    void createSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Admin " + u, "AD" + u, "ad" + u, premium)).getId();
        });
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    private <T> T as(java.util.function.Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private UpdateSchoolRequest profile(String name, String email, String phone, String address) {
        return new UpdateSchoolRequest(name, email, phone, address, "Mysuru", "India",
                "Asia/Kolkata", "INR", "en-IN",
                new SchoolSettingsDto(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY),
                        DayOfWeek.MONDAY, "dd/MM/yyyy", "ADM"));
    }

    // =====================================================================
    // School profile
    // =====================================================================

    @Test
    @DisplayName("returns the caller's own school, resolved from the tenant")
    void returnsOwnSchool() {
        var response = as(() -> schoolAdminService.getCurrentSchool());

        assertThat(response.id()).isNotNull();
        assertThat(response.settings()).isNotNull();
        assertThat(response.settings().workingDays()).isNotEmpty();
    }

    // =====================================================================
    // Logo
    // =====================================================================

    /** A real, decodable picture: every upload is re-saved, so a header alone no longer passes. */
    private static final byte[] PNG = TestImages.png(64, 32);

    @Test
    @DisplayName("a logo is stored, served back with its real type, and survives a profile save")
    void uploadsAndServesLogo() {
        var response = as(() -> schoolAdminService.uploadLogo(PNG));

        // The client gets an API path, never the storage key.
        assertThat(response.logoUrl()).startsWith("/settings/school/logo?v=");
        var logo = as(() -> schoolAdminService.logo()).orElseThrow();
        assertThat(logo.contentType()).isEqualTo("image/png");
        assertThat(ImageType.detect(logo.content())).contains(ImageType.PNG);

        // Saving the profile form must not clear it.
        as(() -> schoolAdminService.updateCurrentSchool(profile("Renamed", null, null, null)));
        assertThat(as(() -> schoolAdminService.logo())).isPresent();
    }

    @Test
    @DisplayName("a file that is not a PNG, JPEG or WebP is refused, whatever it is called")
    void refusesNonImages() {
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'><script/></svg>".getBytes();
        assertThatThrownBy(() -> as(() -> schoolAdminService.uploadLogo(svg)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("PNG, JPEG or WebP");
    }

    @Test
    @DisplayName("a logo over 2 MB is refused")
    void refusesLargeLogo() {
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertThatThrownBy(() -> as(() -> schoolAdminService.uploadLogo(big)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("2 MB");
    }

    @Test
    @DisplayName("replacing and removing a logo leaves no logo behind")
    void replacesAndRemovesLogo() {
        String first = as(() -> schoolAdminService.uploadLogo(PNG)).logoUrl();
        String second = as(() -> schoolAdminService.uploadLogo(TestImages.jpeg(40, 40))).logoUrl();

        assertThat(second).isNotEqualTo(first);
        // A logo is always kept as a PNG, whatever was uploaded.
        assertThat(as(() -> schoolAdminService.logo()).orElseThrow().contentType()).isEqualTo("image/png");

        assertThat(as(() -> schoolAdminService.removeLogo()).logoUrl()).isNull();
        assertThat(as(() -> schoolAdminService.logo())).isEmpty();
    }

    @Test
    @DisplayName("the principal's signature: stored as a PNG, kept by a profile save, replaced and removed")
    void signature() {
        var response = as(() -> schoolAdminService.uploadSignature(TestImages.jpeg(80, 30)));
        assertThat(response.signatureUrl()).startsWith("/settings/school/signature?v=");
        assertThat(as(() -> schoolAdminService.signature()).orElseThrow().contentType()).isEqualTo("image/png");

        as(() -> schoolAdminService.updateCurrentSchool(profile("Renamed", null, null, null)));
        assertThat(as(() -> schoolAdminService.signature())).isPresent();

        String second = as(() -> schoolAdminService.uploadSignature(PNG)).signatureUrl();
        assertThat(second).isNotEqualTo(response.signatureUrl());
        assertThat(as(() -> schoolAdminService.removeSignature()).signatureUrl()).isNull();
        assertThat(as(() -> schoolAdminService.signature())).isEmpty();
        // The logo is a separate picture, untouched.
        assertThat(as(() -> schoolAdminService.getCurrentSchool()).logoUrl()).isNull();
    }

    @Test
    @DisplayName("a signature photographed on grey paper is kept as ink only")
    void signatureInkOnly() throws Exception {
        byte[] photographed = pngOf(TestImages.signature(
                new java.awt.Color(170, 170, 168), new java.awt.Color(25, 30, 60)));
        as(() -> schoolAdminService.uploadSignature(photographed));

        var served = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(
                as(() -> schoolAdminService.signature()).orElseThrow().content()));
        // Trimmed to the ink (the strokes span 20..180 across, 15..65 down), the paper see-through.
        assertThat(served.getWidth()).isLessThan(200);
        assertThat(served.getRGB(1, 1) >>> 24).as("the paper").isZero();
        assertThat(served.getRGB(served.getWidth() / 2, served.getHeight() / 2) >>> 24).as("the ink").isEqualTo(255);
    }

    @Test
    @DisplayName("a signature stored before cleaning is shown clean too")
    void oldSignatureShownClean() throws Exception {
        byte[] photographed = pngOf(TestImages.signature(
                new java.awt.Color(170, 170, 168), new java.awt.Color(25, 30, 60)));
        // As an upload from before cleaning left it: the grey paper and all.
        String key = as(() -> fileStorage.store(schoolId, "signature", "png", photographed));
        as(() -> {
            var school = schoolRepository.findById(schoolId).orElseThrow();
            school.setSignatureUrl(key);
            return schoolRepository.save(school);
        });

        var served = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(
                as(() -> schoolAdminService.signature()).orElseThrow().content()));
        assertThat(served.getWidth()).isLessThan(200);
        assertThat(served.getRGB(1, 1) >>> 24).isZero();
        assertThat(served.getRGB(served.getWidth() / 2, served.getHeight() / 2) >>> 24).isEqualTo(255);
    }

    private static byte[] pngOf(java.awt.image.BufferedImage image) throws java.io.IOException {
        var out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    @DisplayName("updating the profile persists settings through the JSONB column")
    void updatesProfileAndSettings() {
        var updated = as(() -> schoolAdminService.updateCurrentSchool(
                profile("Renamed School", "hello@school.test", "+92 300 0000000", "1 Main Road")));

        assertThat(updated.name()).isEqualTo("Renamed School");
        assertThat(updated.settings().workingDays())
                .containsExactlyInAnyOrder(DayOfWeek.MONDAY, DayOfWeek.TUESDAY);

        // Survives a reload, so it really went to the database.
        var reloaded = as(() -> schoolAdminService.getCurrentSchool());
        assertThat(reloaded.settings().admissionNumberPrefix()).isEqualTo("ADM");
    }

    @Test
    @DisplayName("a school-admin operation without a tenant is refused, not silently empty")
    void requiresATenant() {
        TenantContext.clear();

        assertThatThrownBy(() -> transactionTemplate.execute(
                s -> schoolAdminService.getCurrentSchool()))
                .isInstanceOf(IllegalStateException.class);
    }

    // =====================================================================
    // Campuses
    // =====================================================================

    @Test
    @DisplayName("creating a campus and promoting it moves the primary flag")
    void primaryFlagMoves() {
        as(() -> campusService.create(new CampusRequest(
                "First", "FIRST", null, null, null, null, true)));
        as(() -> campusService.create(new CampusRequest(
                "Second", "SECOND", null, null, null, null, true)));

        List<CampusResponse> campuses = as(() -> campusService.list());

        // Exactly one primary. A partial unique index enforces this, so the
        // service cannot leave two behind even under concurrency.
        assertThat(campuses).filteredOn(CampusResponse::primary)
                .extracting(CampusResponse::name)
                .containsExactly("Second");
    }

    @Test
    @DisplayName("duplicate campus codes are rejected")
    void rejectsDuplicateCampusCode() {
        as(() -> campusService.create(new CampusRequest("A", "DUP", null, null, null, null, false)));

        assertThatThrownBy(() -> as(() -> campusService.create(
                new CampusRequest("B", "DUP", null, null, null, null, false))))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    @DisplayName("the primary campus cannot be deactivated")
    void cannotDeactivatePrimary() {
        var primary = as(() -> campusService.create(
                new CampusRequest("Main", "MAIN", null, null, null, null, true)));

        assertThatThrownBy(() -> as(() -> {
            campusService.deactivate(primary.id());
            return null;
        })).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("a non-primary campus deactivates and drops out of the active list")
    void deactivatesNonPrimary() {
        as(() -> campusService.create(new CampusRequest("Main", "MAIN", null, null, null, null, true)));
        var second = as(() -> campusService.create(
                new CampusRequest("Annexe", "ANNEXE", null, null, null, null, false)));

        as(() -> {
            campusService.deactivate(second.id());
            return null;
        });

        assertThat(as(() -> campusService.get(second.id())).active()).isFalse();
    }

    @Test
    @DisplayName("the plan campus limit is enforced")
    void enforcesPlanCampusLimit() {
        // Move this school to FREE, which allows a single campus.
        var free = planRepository.findByCode("FREE").orElseThrow();
        transactionTemplate.execute(s -> {
            School school = schoolRepository.findById(schoolId).orElseThrow();
            school.setPlan(free);
            return schoolRepository.save(school);
        });

        as(() -> campusService.create(new CampusRequest("Main", "MAIN", null, null, null, null, true)));

        assertThatThrownBy(() -> as(() -> campusService.create(
                new CampusRequest("Second", "SECOND", null, null, null, null, false))))
                .isInstanceOf(CampusService.PlanLimitExceededException.class)
                .hasMessageContaining("Upgrade");
    }

    // =====================================================================
    // Academic sessions
    // =====================================================================

    @Test
    @DisplayName("the first session created becomes current automatically")
    void firstSessionBecomesCurrent() {
        var created = as(() -> sessionService.create(new AcademicSessionRequest(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31))));

        assertThat(created.current()).isTrue();
    }

    @Test
    @DisplayName("overlapping sessions are refused")
    void rejectsOverlappingSessions() {
        as(() -> sessionService.create(new AcademicSessionRequest(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31))));

        assertThatThrownBy(() -> as(() -> sessionService.create(new AcademicSessionRequest(
                "Overlapping", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31)))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("overlap");
    }

    @Test
    @DisplayName("an end date before the start date is refused")
    void rejectsInvertedDates() {
        assertThatThrownBy(() -> as(() -> sessionService.create(new AcademicSessionRequest(
                "Backwards", LocalDate.of(2027, 4, 1), LocalDate.of(2026, 3, 31)))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("changing the current session demotes the previous one")
    void onlyOneSessionIsCurrent() {
        as(() -> sessionService.create(new AcademicSessionRequest(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31))));
        var next = as(() -> sessionService.create(new AcademicSessionRequest(
                "2027-2028", LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31))));

        as(() -> sessionService.setCurrent(next.id()));

        List<AcademicSessionResponse> sessions = as(() -> sessionService.list());
        assertThat(sessions).filteredOn(AcademicSessionResponse::current)
                .extracting(AcademicSessionResponse::name)
                .containsExactly("2027-2028");
    }

    @Test
    @DisplayName("asking for the current session when none is set is a 404, not a null")
    void noCurrentSessionIsNotFound() {
        assertThatThrownBy(() -> as(() -> sessionService.getCurrent()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // =====================================================================
    // Dashboard
    // =====================================================================

    @Test
    @DisplayName("every dashboard figure reflects the data actually present")
    void dashboardFiguresAreReal() {
        as(() -> campusService.create(new CampusRequest("Main", "MAIN", null, null, null, null, true)));
        as(() -> campusService.create(new CampusRequest("Annexe", "ANNEXE", null, null, null, null, false)));
        as(() -> sessionService.create(new AcademicSessionRequest(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31))));

        DashboardResponse dashboard = as(() -> dashboardService.forCurrentSchool());

        assertThat(dashboard.usage().campuses()).isEqualTo(2);
        assertThat(dashboard.usage().academicSessions()).isEqualTo(1);
        assertThat(dashboard.currentSession()).isNotNull();
        assertThat(dashboard.currentSession().name()).isEqualTo("2026-2027");
        assertThat(dashboard.subscription().planCode()).isEqualTo("PREMIUM");
    }

    @Test
    @DisplayName("setup tasks are derived from data, not hardcoded")
    void setupTasksReflectRealState() {
        DashboardResponse before = as(() -> dashboardService.forCurrentSchool());
        assertThat(taskDone(before, "CAMPUS")).isFalse();
        assertThat(taskDone(before, "SCHOOL_PROFILE")).isFalse();

        as(() -> campusService.create(new CampusRequest("Main", "MAIN", null, null, null, null, true)));
        as(() -> schoolAdminService.updateCurrentSchool(
                profile("Complete School", "hi@school.test", "+92 300 1111111", "2 Side Street")));

        DashboardResponse after = as(() -> dashboardService.forCurrentSchool());
        assertThat(taskDone(after, "CAMPUS")).isTrue();
        assertThat(taskDone(after, "SCHOOL_PROFILE")).isTrue();
    }

    @Test
    @DisplayName("modules that do not exist yet are marked unavailable, not reported as zero")
    void unbuiltModulesAreMarkedUnavailable() {
        DashboardResponse dashboard = as(() -> dashboardService.forCurrentSchool());

        // Classes and sections are not built yet. Reporting "0 classes" would
        // be indistinguishable from a school that genuinely has none.
        assertThat(dashboard.setupTasks())
                .filteredOn(task -> task.key().equals("CLASSES"))
                .singleElement()
                .extracting(DashboardResponse.SetupTask::available)
                .isEqualTo(false);
    }

    @Test
    @DisplayName("a module becomes a real task once it is built")
    void builtModulesBecomeActionable() {
        DashboardResponse dashboard = as(() -> dashboardService.forCurrentSchool());

        // Students shipped, so this is now completable rather than upcoming.
        assertThat(dashboard.setupTasks())
                .filteredOn(task -> task.key().equals("STUDENTS"))
                .singleElement()
                .extracting(DashboardResponse.SetupTask::available)
                .isEqualTo(true);
    }

    private boolean taskDone(DashboardResponse dashboard, String key) {
        return dashboard.setupTasks().stream()
                .filter(task -> task.key().equals(key))
                .findFirst().orElseThrow()
                .done();
    }
}

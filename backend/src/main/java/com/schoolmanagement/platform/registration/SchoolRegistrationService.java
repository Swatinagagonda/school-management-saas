package com.schoolmanagement.platform.registration;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.access.AdminAccessService;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.settings.PlatformSettingsService;
import com.schoolmanagement.platform.registration.dto.RegisterSchoolRequest;
import com.schoolmanagement.platform.registration.dto.RegisterSchoolResponse;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.util.Locale;
import java.util.UUID;

/**
 * Creates a new tenant and everything it needs to be usable.
 *
 * <p>The whole thing is <strong>one transaction</strong>. A school with no
 * administrator, or an administrator with no campus, is not a partially
 * successful signup -- it is a broken tenant that someone has to clean up by
 * hand. Either all of it exists or none of it does.
 */
@Service
public class SchoolRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(SchoolRegistrationService.class);

    private static final Month ACADEMIC_YEAR_START = Month.APRIL;

    private final SchoolRepository schoolRepository;
    private final PlanRepository planRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantBootstrap tenantBootstrap;
    private final PlatformSettingsService platformSettings;
    private final AdminAccessService adminAccess;

    public SchoolRegistrationService(SchoolRepository schoolRepository,
                                     PlanRepository planRepository,
                                     RoleRepository roleRepository,
                                     PasswordEncoder passwordEncoder,
                                     TenantBootstrap tenantBootstrap,
                                     PlatformSettingsService platformSettings,
                                     AdminAccessService adminAccess) {
        this.adminAccess = adminAccess;
        this.schoolRepository = schoolRepository;
        this.planRepository = planRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.tenantBootstrap = tenantBootstrap;
        this.platformSettings = platformSettings;
    }

    /**
     * Deliberately NOT annotated {@code @Transactional}.
     *
     * <p>The two steps must be separate transactions, and wrapping them in an
     * outer one would defeat that. See {@link TenantBootstrap} for why.
     */
    public RegisterSchoolResponse register(RegisterSchoolRequest request) {
        String subdomain = request.subdomain().toLowerCase(Locale.ROOT);
        String email = request.adminEmail().toLowerCase(Locale.ROOT);

        // --- Semantic validation: the rules a DTO annotation cannot express ---

        if (schoolRepository.existsBySubdomainIgnoreCase(subdomain)) {
            throw DuplicateResourceException.of("School", "subdomain", subdomain);
        }

        Plan plan = planRepository.findByCode(request.planCodeOrDefault())
                .orElseThrow(() -> ResourceNotFoundException.of("Plan", request.planCodeOrDefault()));

        if (!plan.isActive()) {
            throw new BusinessRuleException("That plan is no longer available");
        }

        Role adminRole = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN")
                .orElseThrow(() -> new IllegalStateException(
                        "SCHOOL_ADMIN system role is missing; migration V3 did not run"));

        // --- Create the tenant ---

        School school = new School(request.schoolName(), generateSchoolCode(subdomain), subdomain, plan);
        school.setEmail(email);
        school.setStatus(SchoolStatus.TRIAL);
        // The trial length is the Super Admin's setting (owner, 2026-11-07), 14 days unless changed.
        school.setTrialEndsAt(Instant.now().plus(Duration.ofDays(platformSettings.current().getDefaultTrialDays())));
        if (request.timezone() != null && !request.timezone().isBlank()) {
            school.setTimezone(request.timezone());
        }
        if (request.currency() != null && !request.currency().isBlank()) {
            school.setCurrency(request.currency().toUpperCase(Locale.ROOT));
        }
        User admin = new User(null, email,
                passwordEncoder.encode(request.password()),
                request.adminFirstName(), request.adminLastName());

        // Step 1: school and administrator, committed on their own.
        School saved = tenantBootstrap.createSchoolAndAdmin(school, admin, adminRole);
        final Long schoolId = saved.getId();

        // Step 2: tenant-scoped defaults. The tenant is set BEFORE the
        // transaction opens, because Hibernate reads it when the Session is
        // created and never again.
        try {
            TenantContext.runAs(schoolId, () -> {
                tenantBootstrap.createTenantDefaults(defaultCampus(request.schoolName()), defaultSession());
                // Nobody else could switch anything on yet, so the school's first admin has everything.
                adminAccess.grantEverything(admin.getId());
            });
        } catch (RuntimeException failure) {
            // Compensate, so a failure never leaves a half-built tenant that
            // someone has to clean up by hand.
            tenantBootstrap.deleteSchool(schoolId);
            throw failure;
        }

        school = saved;

        log.info("Registered school {} (subdomain {}) on plan {}",
                schoolId, subdomain, plan.getCode());

        return new RegisterSchoolResponse(
                school.getUuid(),
                school.getName(),
                school.getSubdomain(),
                plan.getCode(),
                admin.getUuid(),
                admin.getEmail(),
                "School registered. Sign in with your administrator email to continue.");
    }

    /**
     * A new demo copy and its office account (owner, 2026-11-09): marked demo
     * from the start, with its own DEMO number, no plan dates, and the same
     * campus, school year and document lists a registered school gets. Only
     * the demo builder calls this; the office account's password is random
     * and never shown. Not ready, so the demo sign-in does not open it yet.
     *
     * @return the new school's id and its office account
     */
    public DemoStart registerDemo(String schoolName, String adminEmail) {
        String subdomain = "sunrise-demo-" + UUID.randomUUID().toString().substring(0, 8);
        Plan plan = planRepository.findByCode("PREMIUM")
                .orElseThrow(() -> ResourceNotFoundException.of("Plan", "PREMIUM"));
        Role adminRole = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN")
                .orElseThrow(() -> new IllegalStateException("SCHOOL_ADMIN system role is missing"));

        School school = School.demo(schoolName, generateSchoolCode(subdomain), subdomain, plan);
        school.setEmail(adminEmail);
        User admin = new User(null, adminEmail,
                passwordEncoder.encode(UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "")), "Office", "Admin");

        School saved = tenantBootstrap.createSchoolAndAdmin(school, admin, adminRole);
        Long schoolId = saved.getId();
        try {
            TenantContext.runAs(schoolId, () -> {
                tenantBootstrap.createTenantDefaults(defaultCampus(schoolName), defaultSession());
                adminAccess.grantEverything(admin.getId());
            });
        } catch (RuntimeException failure) {
            tenantBootstrap.deleteSchool(schoolId);
            throw failure;
        }
        return new DemoStart(schoolId, admin.getId(), admin.getUuid());
    }

    /**
     * A school the Super Admin adds (owner, 2026-12-07): on a trial, with its default campus and school year, and
     * no account yet; the caller then makes its principal. The web address is made from the name. On any failure
     * here the school is removed again.
     */
    public School createByPlatform(String schoolName, String email) {
        // The same starting plan a school that registered itself got.
        Plan plan = planRepository.findByCode("FREE")
                .orElseThrow(() -> new IllegalStateException("The default plan is missing"));
        String subdomain = uniqueSubdomain(schoolName);
        School school = new School(schoolName.trim(), generateSchoolCode(subdomain), subdomain, plan);
        school.setEmail(email.toLowerCase(Locale.ROOT));
        school.setStatus(SchoolStatus.TRIAL);
        school.setTrialEndsAt(Instant.now().plus(Duration.ofDays(platformSettings.current().getDefaultTrialDays())));
        School saved = tenantBootstrap.createSchool(school);
        try {
            TenantContext.runAs(saved.getId(), () ->
                    tenantBootstrap.createTenantDefaults(defaultCampus(schoolName.trim()), defaultSession()));
        } catch (RuntimeException failure) {
            tenantBootstrap.deleteSchool(saved.getId());
            throw failure;
        }
        log.info("Super Admin added school {} ({})", saved.getId(), subdomain);
        return saved;
    }

    /** "Green Valley School" as green-valley-school, with a number added when taken. */
    private String uniqueSubdomain(String schoolName) {
        String base = schoolName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (base.length() < 3) {
            base = "school";
        }
        base = base.length() > 50 ? base.substring(0, 50).replaceAll("-+$", "") : base;
        String candidate = base;
        int n = 2;
        while (schoolRepository.existsBySubdomainIgnoreCase(candidate)) {
            candidate = base + "-" + n++;
        }
        return candidate;
    }

    /** What the demo builder needs to carry on: the copy and its office account. */
    public record DemoStart(Long schoolId, Long adminId, UUID adminUuid) {
    }

    private Campus defaultCampus(String schoolName) {
        Campus campus = new Campus(schoolName + " (Main)", "MAIN", true);
        campus.setActive(true);
        return campus;
    }

    /**
     * Creates the academic year the current date falls in.
     *
     * <p>Assumes an April start, which matches the South Asian school year.
     * Configurable per school in Phase 5; the school can also simply rename or
     * replace this session.
     */
    private AcademicSession defaultSession() {
        LocalDate today = LocalDate.now();
        int startYear = today.getMonthValue() >= ACADEMIC_YEAR_START.getValue()
                ? today.getYear()
                : today.getYear() - 1;

        LocalDate start = LocalDate.of(startYear, ACADEMIC_YEAR_START, 1);
        LocalDate end = start.plusYears(1).minusDays(1);

        return new AcademicSession("%d-%d".formatted(startYear, startYear + 1), start, end, true);
    }

    /**
     * A short, stable code used as a prefix in document numbering.
     *
     * <p>Derived from the subdomain and made unique by a numeric suffix if
     * needed. Uniqueness is also a database constraint, so a race between two
     * signups fails loudly rather than producing duplicates.
     */
    private String generateSchoolCode(String subdomain) {
        String base = subdomain.replaceAll("[^a-z0-9]", "").toUpperCase(Locale.ROOT);
        base = base.length() > 8 ? base.substring(0, 8) : base;
        if (base.isEmpty()) {
            base = "SCH";
        }

        String candidate = base;
        int suffix = 1;
        while (schoolRepository.existsByCodeIgnoreCase(candidate)) {
            candidate = base + suffix++;
            if (suffix > 999) {
                throw new BusinessRuleException("Could not allocate a unique school code");
            }
        }
        return candidate;
    }
}

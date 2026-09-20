package com.schoolmanagement.people.staff;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.token.TokenRevocationService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.StaffSummary;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Staff management for the caller's school.
 *
 * <p>No method takes a school id and none checks ownership: the repository is
 * tenant-filtered by Hibernate and the rows are protected by a PostgreSQL
 * policy. A staff member belonging to another school is not found, so a
 * foreign id yields 404 rather than 403.
 */
@Service
public class StaffService {

    private static final Logger log = LoggerFactory.getLogger(StaffService.class);

    /** Roles a school administrator may grant. SUPER_ADMIN is not one of them. */
    private static final List<String> GRANTABLE_ROLES =
            List.of("SCHOOL_ADMIN", "TEACHER", "ACCOUNTANT", "STAFF");

    private final StaffRepository staffRepository;
    private final CampusRepository campusRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final TokenRevocationService tokenRevocationService;
    private final NumberSequenceService numberSequenceService;
    private final PasswordEncoder passwordEncoder;
    private final StaffMapper mapper;

    public StaffService(StaffRepository staffRepository,
                        CampusRepository campusRepository,
                        UserRepository userRepository,
                        RoleRepository roleRepository,
                        TokenRevocationService tokenRevocationService,
                        NumberSequenceService numberSequenceService,
                        PasswordEncoder passwordEncoder,
                        StaffMapper mapper) {
        this.staffRepository = staffRepository;
        this.campusRepository = campusRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.tokenRevocationService = tokenRevocationService;
        this.numberSequenceService = numberSequenceService;
        this.passwordEncoder = passwordEncoder;
        this.mapper = mapper;
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Transactional(readOnly = true)
    public PageResponse<StaffSummary> search(String search,
                                             StaffType type,
                                             StaffStatus status,
                                             Gender gender,
                                             UUID campusId,
                                             Pageable pageable) {
        Page<Staff> page = staffRepository.findAll(
                StaffSpecifications.filter(search, type, status, gender, campusId), pageable);

        return PageResponse.from(page, mapper::toSummary);
    }

    @Transactional(readOnly = true)
    public StaffDetail get(UUID id) {
        return toDetail(find(id));
    }

    /**
     * Teachers available for assignment.
     *
     * <p>Consumed by the academics module in Phase 8 to populate class-teacher
     * and subject-teacher pickers, so it deliberately returns only employees
     * who can actually be given a class.
     */
    @Transactional(readOnly = true)
    public List<StaffSummary> listAvailableTeachers() {
        return staffRepository
                .findAllByStaffTypeAndStatusAndDeletedAtIsNullOrderByFirstNameAsc(
                        StaffType.TEACHING, StaffStatus.ACTIVE)
                .stream()
                .map(mapper::toSummary)
                .toList();
    }

    // =====================================================================
    // Write
    // =====================================================================

    /**
     * Hires a staff member, optionally with a login account.
     *
     * <p><strong>One transaction.</strong> A staff record whose login failed
     * to create, or an orphan account with no employee behind it, is not a
     * partially successful hire -- it is a mess someone has to clean up by
     * hand. Either both exist or neither does.
     */
    @Transactional
    public StaffDetail hire(StaffRequest request) {
        validateDates(request);

        String employeeNumber = numberSequenceService.next(NumberSequenceService.EMPLOYEE, "EMP");

        Staff staff = new Staff(employeeNumber, request.firstName(), request.lastName(),
                request.gender(), request.phone(), request.designation(),
                request.staffType(), request.joiningDate());

        applyOptionalFields(staff, request);
        staff.setCampus(resolveCampus(request.campusId()));

        if (request.login() != null) {
            staff.setUser(createLogin(request.login(), request.firstName(), request.lastName()));
        }

        Staff saved = staffRepository.save(staff);
        log.info("Hired staff {} ({}) as {}", saved.getId(), employeeNumber, request.staffType());

        return toDetail(saved);
    }

    @Transactional
    public StaffDetail update(UUID id, StaffRequest request) {
        validateDates(request);
        Staff staff = find(id);

        staff.setFirstName(request.firstName());
        staff.setLastName(request.lastName());
        staff.setGender(request.gender());
        staff.setPhone(request.phone());
        staff.setDesignation(request.designation());
        staff.setStaffType(request.staffType());
        staff.setJoiningDate(request.joiningDate());
        applyOptionalFields(staff, request);

        if (request.campusId() != null) {
            staff.setCampus(resolveCampus(request.campusId()));
        }

        // A login is added through this endpoint only if one does not exist.
        // Replacing an existing account silently would strand its sessions.
        if (request.login() != null && !staff.hasLogin()) {
            staff.setUser(createLogin(request.login(), request.firstName(), request.lastName()));
        }

        return toDetail(staffRepository.save(staff));
    }

    /**
     * Changes employment status, and keeps the login in step.
     *
     * <p>Someone who has resigned must not retain access to student records,
     * so their account is suspended and every session revoked. Leaving the
     * account alive until someone remembers to disable it is precisely how
     * former employees keep access for months.
     */
    @Transactional
    public StaffDetail changeStatus(UUID id, UpdateStaffStatusRequest request) {
        Staff staff = find(id);
        StaffStatus previous = staff.getStatus();
        staff.setStatus(request.status());

        if (staff.hasLogin()) {
            User user = staff.getUser();
            boolean shouldHaveAccess = request.status().permitsSystemAccess();

            if (!shouldHaveAccess && user.getStatus() == UserStatus.ACTIVE) {
                user.setStatus(UserStatus.SUSPENDED);
                userRepository.save(user);
                tokenRevocationService.revokeAllSessionsNow(
                        user.getId(), "staff member is no longer employed");
            } else if (shouldHaveAccess && user.getStatus() == UserStatus.SUSPENDED) {
                user.setStatus(UserStatus.ACTIVE);
                userRepository.save(user);
            }
        }

        Staff saved = staffRepository.save(staff);
        log.info("Staff {} status changed from {} to {}{}",
                saved.getId(), previous, request.status(),
                request.reason() == null ? "" : " (" + request.reason() + ")");

        return toDetail(saved);
    }

    /**
     * Archives a staff member.
     *
     * <p>Never a hard delete: payroll history, attendance they marked and
     * marks they entered all reference this row.
     */
    @Transactional
    public void archive(UUID id) {
        Staff staff = find(id);

        if (staff.isDeleted()) {
            return;
        }

        if (staff.hasLogin() && staff.getUser().getStatus() == UserStatus.ACTIVE) {
            User user = staff.getUser();
            user.setStatus(UserStatus.SUSPENDED);
            userRepository.save(user);
            tokenRevocationService.revokeAllSessionsNow(
                    user.getId(), "staff record was archived");
        }

        staff.markDeleted();
        staffRepository.save(staff);
        log.info("Staff {} archived", staff.getId());
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private Staff find(UUID id) {
        return staffRepository.findByUuid(id)
                .filter(staff -> !staff.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", id));
    }

    private void validateDates(StaffRequest request) {
        if (request.dateOfBirth() != null
                && request.joiningDate().isBefore(request.dateOfBirth())) {
            throw new BusinessRuleException("Joining date cannot be before the date of birth");
        }
    }

    private void applyOptionalFields(Staff staff, StaffRequest request) {
        staff.setDateOfBirth(request.dateOfBirth());
        staff.setEmail(request.email());
        staff.setAddress(request.address());
        staff.setCity(request.city());
        staff.setPhotoUrl(request.photoUrl());
        staff.setDepartment(request.department());
        staff.setQualification(request.qualification());
        staff.setExperienceYears(request.experienceYears());
        staff.setBasicSalary(request.basicSalary());
    }

    /**
     * Resolves the campus, defaulting to the school's primary one.
     *
     * <p>A foreign campus id is simply not found, because the repository is
     * tenant-filtered.
     */
    private Campus resolveCampus(UUID campusId) {
        if (campusId == null) {
            return campusRepository.findByPrimaryTrue().orElse(null);
        }
        return campusRepository.findByUuid(campusId)
                .orElseThrow(() -> ResourceNotFoundException.of("Campus", campusId));
    }

    /**
     * Creates the sign-in account.
     *
     * <p>The role is checked against an allow-list rather than looked up
     * blindly. Without that, a school administrator could pass
     * {@code SUPER_ADMIN} and mint themselves a platform operator -- a
     * privilege escalation from one string in a request body.
     */
    private User createLogin(CreateLoginRequest request, String firstName, String lastName) {
        Long schoolId = TenantContext.require();
        String email = request.email().toLowerCase(Locale.ROOT);

        if (!GRANTABLE_ROLES.contains(request.roleCode())) {
            throw new BusinessRuleException("That role cannot be granted");
        }

        if (userRepository.findByEmailAndSchoolId(email, schoolId).isPresent()) {
            throw DuplicateResourceException.of("User", "email", email);
        }

        Role role = roleRepository.findSystemRoleByCode(request.roleCode())
                .orElseThrow(() -> ResourceNotFoundException.of("Role", request.roleCode()));

        // The account carries the employee's real name: it is the same person,
        // not a separate identity, and "imran" scraped from an email address
        // is what ends up printed on an audit log.
        User user = new User(schoolId, email,
                passwordEncoder.encode(request.initialPassword()),
                firstName, lastName);
        user.addRole(role);

        // The administrator chose this password, so it is a shared secret
        // until the employee replaces it on first sign-in.
        user.setMustChangePassword(true);

        User saved = userRepository.save(user);
        // Email only. The password is never logged.
        log.info("Created login {} for staff with role {}", email, request.roleCode());
        return saved;
    }

    private StaffDetail toDetail(Staff staff) {
        String loginEmail = staff.hasLogin() ? staff.getUser().getEmail() : null;
        List<String> roles = staff.hasLogin()
                ? List.copyOf(staff.getUser().roleCodes())
                : List.of();
        return mapper.toDetail(staff, loginEmail, roles);
    }
}

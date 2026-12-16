package com.schoolmanagement.people.staff;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.password.PasswordResetService;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.iam.account.AccountProvisioner;
import com.schoolmanagement.iam.account.RoleAllowList;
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
import com.schoolmanagement.platform.plan.PlanFeature;
import com.schoolmanagement.platform.plan.PlanGuard;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.ImagePreparer;
import com.schoolmanagement.common.storage.StoredFiles;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.people.staff.dto.CheckinCard;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.data.domain.Sort;
import java.time.LocalDate;
import java.util.Optional;

import java.util.List;
import java.util.Objects;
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

    private final StaffRepository staffRepository;
    private final CampusRepository campusRepository;
    private final UserRepository userRepository;
    private final AccountProvisioner accountProvisioner;
    private final TokenRevocationService tokenRevocationService;
    private final NumberSequenceService numberSequenceService;
    private final StaffMapper mapper;
    private final PasswordResetService passwordResetService;
    private final FileStorage fileStorage;
    private final StoredFiles storedFiles;
    private final StaffCardLinks cardLinks;
    private final PlanGuard planGuard;
    /** Only the principal gives the Principal or Admin role (owner, 2026-12-07). */
    private final TopRoles topRoles;

    private final SchoolClock clock;

    public StaffService(StaffRepository staffRepository,
                        CampusRepository campusRepository,
                        UserRepository userRepository,
                        AccountProvisioner accountProvisioner,
                        TokenRevocationService tokenRevocationService,
                        NumberSequenceService numberSequenceService,
                        StaffMapper mapper,
                        PasswordResetService passwordResetService,
                        FileStorage fileStorage,
                        StoredFiles storedFiles,
                        StaffCardLinks cardLinks,
                        PlanGuard planGuard,
                        TopRoles topRoles,
                        SchoolClock clock) {
        this.clock = clock;
        this.cardLinks = cardLinks;
        this.planGuard = planGuard;
        this.topRoles = topRoles;
        this.passwordResetService = passwordResetService;
        this.fileStorage = fileStorage;
        this.storedFiles = storedFiles;
        this.staffRepository = staffRepository;
        this.campusRepository = campusRepository;
        this.userRepository = userRepository;
        this.accountProvisioner = accountProvisioner;
        this.tokenRevocationService = tokenRevocationService;
        this.numberSequenceService = numberSequenceService;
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
        // The plan's staff limit (owner, 2026-11-07).
        planGuard.requireStaffRoom(staffRepository.countByStatusAndDeletedAtIsNull(StaffStatus.ACTIVE) + 1);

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
        // The last working day (owner, 2026-12-16, V85): kept for those who have left, cleared for those who have not.
        if (request.status() == StaffStatus.RESIGNED || request.status() == StaffStatus.TERMINATED) {
            LocalDate day = request.lastWorkingDay() != null ? request.lastWorkingDay()
                    : staff.getLeftOn() != null && previous == request.status() ? staff.getLeftOn() : clock.today();
            if (day.isBefore(staff.getJoiningDate())) {
                throw new BusinessRuleException("The last working day cannot be before the joining date ("
                        + staff.getJoiningDate() + ").");
            }
            if (day.isAfter(clock.today().plusDays(90))) {
                throw new BusinessRuleException("The last working day is too far ahead.");
            }
            staff.setLeftOn(day);
        } else {
            staff.setLeftOn(null);
        }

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

    /**
     * Gives a staff member's login a temporary password they must replace at
     * their next sign-in -- the school office's answer to "I forgot my
     * password". Their status is left alone: a suspended login stays so.
     */
    @Transactional
    public void resetLoginPassword(UUID id, String temporaryPassword) {
        Staff staff = find(id);
        // users is not tenant-aware, so the login is checked against the
        // caller's school as well as reached through a tenant-scoped row.
        if (!staff.hasLogin() || !Objects.equals(staff.getUser().getSchoolId(), TenantContext.require())) {
            throw new ResourceNotFoundException("This staff member has no login");
        }
        passwordResetService.setTemporaryPassword(staff.getUser(), temporaryPassword);
    }

    // =====================================================================
    // Photo
    // =====================================================================

    /** A photo's bytes and the type they were checked to be. */
    public record Photo(byte[] content, String contentType) {
    }

    @Transactional
    public StaffDetail uploadPhoto(UUID id, byte[] content) {
        // Re-saved, so no camera metadata (a GPS position) is kept.
        ImagePreparer.Prepared photo = ImagePreparer.prepare(content, ImagePreparer.Use.PHOTO, "photo");
        Staff staff = find(id);
        String previous = staff.getPhotoUrl();

        String key = fileStorage.store(TenantContext.require(), "staffphotos", photo.type().extension(),
                photo.content());
        staff.setPhotoUrl(key);
        Staff saved = staffRepository.save(staff);
        storedFiles.replaced(TenantContext.require(), key, previous);
        return toDetail(saved);
    }

    /** The photo, or empty. Another school's staff member is not found, so neither is their photo. */
    @Transactional(readOnly = true)
    public Optional<Photo> photo(UUID id) {
        Staff staff = find(id);
        String key = staff.getPhotoUrl();
        if (key == null) {
            return Optional.empty();
        }
        return fileStorage.read(TenantContext.require(), key)
                .flatMap(bytes -> ImageType.fromKey(key).map(t -> new Photo(bytes, t.contentType())));
    }

    @Transactional
    public StaffDetail removePhoto(UUID id) {
        Staff staff = find(id);
        String key = staff.getPhotoUrl();
        staff.setPhotoUrl(null);
        Staff saved = staffRepository.save(staff);
        storedFiles.removed(TenantContext.require(), key);
        return toDetail(saved);
    }

    // =====================================================================
    // Check-in card
    // =====================================================================

    @Transactional(readOnly = true)
    public CheckinCard card(UUID id) {
        return toCard(find(id));
    }

    /**
     * A replacement card, for one that was lost or lent out. The old card's
     * QR code stops working the moment this returns.
     */
    @Transactional
    public CheckinCard reissueCard(UUID id) {
        Staff staff = find(id);
        staff.reissueCheckinToken();
        log.info("Issued a new check-in card for staff {}", staff.getId());
        return toCard(staffRepository.save(staff));
    }

    /** Cards for everyone still working here, for printing a batch. */
    @Transactional(readOnly = true)
    public List<CheckinCard> activeCards() {
        return staffRepository.findAll(StaffSpecifications.filter(null, null, StaffStatus.ACTIVE, null, null),
                        Sort.by("firstName", "lastName")).stream()
                .map(this::toCard)
                .toList();
    }

    private CheckinCard toCard(Staff staff) {
        return new CheckinCard(staff.getUuid(), staff.getEmployeeNumber(), staff.fullName(),
                staff.getDesignation(), staff.getDepartment(), mapper.photoPath(staff),
                cardLinks.forCard(staff));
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
        // No photo here: it is uploaded on its own, so saving the form can
        // neither erase it nor point it at another file.
        staff.setDepartment(request.department());
        staff.setBloodGroup(request.bloodGroup() == null || request.bloodGroup().isBlank()
                ? null : request.bloodGroup().strip());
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
     * <p>Through the shared provisioner, restricted to the staff roles. The
     * request's {@code @Pattern} already refuses anything else with a 400; the
     * allow-list is the second, independent refusal for any caller that
     * bypasses request validation. Portal roles are on neither list: a parent
     * or student account exists only through portal provisioning, which ties
     * it to the children it may see.
     */
    private User createLogin(CreateLoginRequest request, String firstName, String lastName) {
        topRoles.check(request.roleCode());
        return accountProvisioner.createAccount(RoleAllowList.STAFF, request.roleCode(),
                request.email(), request.initialPassword(), firstName, lastName);
    }

    private StaffDetail toDetail(Staff staff) {
        String loginEmail = staff.hasLogin() ? staff.getUser().getEmail() : null;
        List<String> roles = staff.hasLogin()
                ? List.copyOf(staff.getUser().roleCodes())
                : List.of();
        return mapper.toDetail(staff, loginEmail, roles);
    }
}

package com.schoolmanagement.platform.admin;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.token.TokenRevocationService;
import com.schoolmanagement.iam.password.PasswordResetService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.registration.SchoolRegistrationService;
import com.schoolmanagement.platform.registration.TenantBootstrap;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Super Admin gives a school its principal (owner, 2026-12-07, "a"): the provider adds the school and its
 * principal's sign-in (an email and a password the provider chooses, to be changed at first sign-in); the principal
 * then fills in the school's information and adds admins and staff. The principal gets a staff record too, so leave
 * and "Principal away" work from day one. The school's other accounts are never touched here.
 */
@Service
public class PlatformPrincipals {

    /** The principal: name, phone and gender for the staff record; sign-in email and the password to start with. */
    public record NewPrincipal(
            @NotBlank(message = "First name is required") @Size(max = 80) String firstName,
            @NotBlank(message = "Last name is required") @Size(max = 80) String lastName,
            @NotNull(message = "Gender is required") Gender gender,
            @NotBlank(message = "Phone number is required") @Size(max = 30) String phone,
            @NotBlank(message = "Sign-in email is required") @Email(message = "Enter a valid email address") @Size(max = 255) String email,
            @NotBlank(message = "A password is required")
            @Size(min = 10, max = 200, message = "Password must be at least 10 characters") String password) {
    }

    /** A new school and its principal. */
    public record NewSchool(
            @NotBlank(message = "School name is required") @Size(max = 150) String schoolName,
            @NotNull @Valid NewPrincipal principal) {
    }

    /** One principal of a school, as the Super Admin sees them. */
    public record PrincipalView(UUID id, String name, String email, boolean canSignIn, boolean mustChangePassword) {
    }

    /** The school added, and its principal. */
    public record AddedSchool(UUID schoolId, String schoolName, String schoolCode, PrincipalView principal) {
    }

    static final String PRINCIPAL_ADDED = "PRINCIPAL_ADDED";
    static final String PASSWORD_RESET = "PRINCIPAL_PASSWORD_RESET";
    static final String SIGN_IN_CHANGED = "PRINCIPAL_SIGN_IN_CHANGED";

    private final SchoolRepository schools;
    private final SchoolRegistrationService registration;
    private final TenantBootstrap bootstrap;
    private final StaffService staffService;
    private final StaffRepository staff;
    private final UserRepository users;
    private final PasswordResetService passwords;
    private final TokenRevocationService sessions;
    private final AuditLogService audit;
    private final TransactionTemplate transaction;

    public PlatformPrincipals(SchoolRepository schools, SchoolRegistrationService registration, TenantBootstrap bootstrap,
                              StaffService staffService, StaffRepository staff, UserRepository users,
                              PasswordResetService passwords,
                              TokenRevocationService sessions, AuditLogService audit,
                              PlatformTransactionManager transactionManager) {
        this.schools = schools;
        this.registration = registration;
        this.bootstrap = bootstrap;
        this.staffService = staffService;
        this.staff = staff;
        this.users = users;
        this.passwords = passwords;
        this.sessions = sessions;
        this.audit = audit;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Adds a school and its principal; if the principal cannot be made, the school is removed again. */
    public AddedSchool addSchool(NewSchool request) {
        School school = registration.createByPlatform(request.schoolName(), request.principal().email());
        try {
            PrincipalView principal = addPrincipal(school.getId(), request.principal());
            return new AddedSchool(school.getUuid(), school.getName(), school.getCode(), principal);
        } catch (RuntimeException failure) {
            bootstrap.deleteSchool(school.getId());
            throw failure;
        }
    }

    /** Gives an existing school a principal. */
    public PrincipalView addPrincipal(UUID schoolId, NewPrincipal request) {
        return addPrincipal(schoolId(schoolId), request);
    }

    public List<PrincipalView> principals(UUID schoolId) {
        Long id = schoolId(schoolId);
        return TenantContext.runAs(id, () -> transaction.execute(s ->
                users.findBySchoolIdAndRoleCode(id, "PRINCIPAL").stream().map(PlatformPrincipals::view).toList()));
    }

    /** A new password the principal must change at their next sign-in. */
    public PrincipalView resetPassword(UUID schoolId, UUID principalId, String password) {
        Long id = schoolId(schoolId);
        return TenantContext.runAs(id, () -> transaction.execute(s -> {
            User principal = principal(id, principalId);
            passwords.setTemporaryPassword(principal, password);
            audit.record(PASSWORD_RESET, "USER", principal.getUuid().toString(), null, Map.of("mustChange", true));
            return view(principal);
        }));
    }

    /** Switches the principal's sign-in on or off; off signs them out everywhere. */
    public PrincipalView signIn(UUID schoolId, UUID principalId, boolean on) {
        Long id = schoolId(schoolId);
        return TenantContext.runAs(id, () -> transaction.execute(s -> {
            User principal = principal(id, principalId);
            boolean was = principal.getStatus().permitsLogin();
            if (on != was) {
                principal.setStatus(on ? UserStatus.ACTIVE : UserStatus.SUSPENDED);
                users.save(principal);
                if (!on) {
                    sessions.revokeAllSessionsNow(principal.getId(), "sign-in switched off by the Super Admin");
                }
                audit.record(SIGN_IN_CHANGED, "USER", principal.getUuid().toString(), Map.of("signIn", was), Map.of("signIn", on));
            }
            return view(principal);
        }));
    }

    // =====================================================================

    private PrincipalView addPrincipal(Long schoolId, NewPrincipal p) {
        return TenantContext.runAs(schoolId, () -> transaction.execute(s -> {
            StaffDetail made = staffService.hire(new StaffRequest(p.firstName().trim(), p.lastName().trim(), p.gender(),
                    p.phone().trim(), "Principal", StaffType.ADMIN, LocalDate.now(), null, null, p.email().trim(),
                    null, null, null, null, null, null,
                    new CreateLoginRequest(p.email().trim(), p.password(), "PRINCIPAL")));
            Staff record = staff.findByUuid(made.id()).orElseThrow();
            User principal = record.getUser();
            // The provider chose this password: the principal replaces it at their first sign-in.
            principal.setMustChangePassword(true);
            users.save(principal);
            audit.record(PRINCIPAL_ADDED, "USER", principal.getUuid().toString(), null, Map.of("email", principal.getEmail()));
            return view(principal);
        }));
    }

    private User principal(Long schoolId, UUID principalId) {
        return users.findByUuid(principalId)
                .filter(u -> schoolId.equals(u.getSchoolId()) && u.roleCodes().contains("PRINCIPAL"))
                .orElseThrow(() -> ResourceNotFoundException.of("Principal", principalId));
    }

    private Long schoolId(UUID schoolId) {
        return schools.findByUuid(schoolId).map(School::getId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
    }

    private static PrincipalView view(User u) {
        return new PrincipalView(u.getUuid(), u.fullName(), u.getEmail(), u.getStatus().permitsLogin(), u.isMustChangePassword());
    }
}

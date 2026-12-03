package com.schoolmanagement.iam.access;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.ImagePreparer;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.common.storage.StoredFiles;
import com.schoolmanagement.iam.access.AdminAccessService.AdminView;
import com.schoolmanagement.iam.account.AccountProvisioner;
import com.schoolmanagement.iam.account.RoleAllowList;
import com.schoolmanagement.iam.token.TokenRevocationService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Admin access, the accounts (owner, 2026-12-01, like the video the owner sent): adding a school admin, who starts
 * with sign-in off and nothing extra switched on, and switching an admin's sign-in on or off. Apart from
 * {@link AdminAccessService}, which every request's sign-in check uses, so creating accounts does not sit in it.
 */
@Service
public class AdminAccounts {

    public static final String ADMIN_ADDED = "ADMIN_ADDED";
    public static final String SIGN_IN_CHANGED = "ADMIN_SIGN_IN_CHANGED";
    public static final String PASSWORD_RESET = "ADMIN_PASSWORD_RESET";

    /** A new admin: the name, how they sign in, and the password they must change at their first sign-in. */
    public record NewAdmin(String firstName, String lastName, String email, String phone, String password,
                           UUID campusId) {
    }

    /** A photo's bytes and the type they were checked to be. */
    public record Photo(byte[] content, String contentType) {
    }

    private final AdminAccessService access;
    private final UserRepository users;
    private final AuditLogService audit;
    private final AccountProvisioner accounts;
    private final TokenRevocationService sessions;
    private final FileStorage files;
    private final StoredFiles storedFiles;
    private final com.schoolmanagement.iam.password.PasswordResetService passwords;

    public AdminAccounts(AdminAccessService access, UserRepository users, AuditLogService audit,
                         AccountProvisioner accounts, TokenRevocationService sessions, FileStorage files,
                         StoredFiles storedFiles, com.schoolmanagement.iam.password.PasswordResetService passwords) {
        this.passwords = passwords;
        this.access = access;
        this.users = users;
        this.audit = audit;
        this.accounts = accounts;
        this.sessions = sessions;
        this.files = files;
        this.storedFiles = storedFiles;
    }

    /**
     * Adds a school admin. Sign-in starts off and nothing extra is switched on: the principal chooses the
     * permissions, then switches sign-in on. The password is the principal's choice, so it must be changed at the
     * first sign-in (as for staff accounts).
     */
    @Transactional
    public AdminView add(NewAdmin request) {
        User admin = accounts.createAccount(RoleAllowList.STAFF, AdminAccessService.SCHOOL_ADMIN, request.email(), request.password(),
                request.firstName(), request.lastName());
        admin.setPhone(blankToNull(request.phone()));
        admin.setStatus(UserStatus.SUSPENDED);
        users.save(admin);
        audit.record(ADMIN_ADDED, "USER", admin.getUuid().toString(), null, Map.of("name", admin.fullName()));
        if (request.campusId() != null) {
            // "Admin of" one campus, chosen when adding: nothing else switched on yet.
            return access.change(admin.getUuid(), java.util.EnumSet.noneOf(AdminFeature.class), request.campusId());
        }
        return access.view(admin);
    }

    /** Switches an admin's sign-in on or off. Off signs them out everywhere straight away. */
    @Transactional
    public AdminView signIn(UUID adminId, boolean on) {
        User admin = access.admin(adminId);
        boolean was = admin.getStatus().permitsLogin();
        if (on && !was) {
            admin.setStatus(UserStatus.ACTIVE);
            users.save(admin);
        } else if (!on && was) {
            admin.setStatus(UserStatus.SUSPENDED);
            users.save(admin);
            sessions.revokeAllSessionsNow(admin.getId(), "sign-in switched off under Admin access");
        }
        if (on != was) {
            audit.record(SIGN_IN_CHANGED, "USER", admin.getUuid().toString(), Map.of("signIn", was), Map.of("signIn", on));
        }
        return access.view(admin);
    }

    /**
     * Gives an admin a new password they must change at their next sign-in (owner, 2026-12-02: the lock button in
     * Admin access), for an admin who forgot theirs. They are signed out everywhere. The same reset as staff
     * accounts; recorded, without the password.
     */
    @Transactional
    public AdminView resetPassword(UUID adminId, String password) {
        User admin = access.admin(adminId);
        passwords.setTemporaryPassword(admin, password);
        audit.record(PASSWORD_RESET, "USER", admin.getUuid().toString(), null, Map.of("mustChange", true));
        return access.view(admin);
    }

    /**
     * Sets an admin's photo (owner, 2026-12-01: "Photo (optional)" when adding an admin, like the video). PNG, JPEG
     * or WebP, checked and re-saved as staff photos are, so no camera metadata (a GPS position) is kept.
     */
    @Transactional
    public AdminView uploadPhoto(UUID adminId, byte[] content) {
        ImagePreparer.Prepared photo = ImagePreparer.prepare(content, ImagePreparer.Use.PHOTO, "photo");
        User admin = access.admin(adminId);
        String previous = admin.getPhotoUrl();
        String key = files.store(TenantContext.require(), "userphotos", photo.type().extension(), photo.content());
        admin.setPhotoUrl(key);
        users.save(admin);
        storedFiles.replaced(TenantContext.require(), key, previous);
        return access.view(admin);
    }

    /** An admin's photo, or empty. Another school's admin is not found, so neither is their photo. */
    @Transactional(readOnly = true)
    public Optional<Photo> photo(UUID adminId) {
        return photoOf(access.admin(adminId));
    }

    /** A person's own account photo, or empty: for their top bar when they have no staff photo. */
    public Optional<Photo> photoOf(User user) {
        String key = user.getPhotoUrl();
        if (key == null || user.getSchoolId() == null) {
            return Optional.empty();
        }
        return files.read(user.getSchoolId(), key)
                .flatMap(bytes -> ImageType.fromKey(key).map(t -> new Photo(bytes, t.contentType())));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}

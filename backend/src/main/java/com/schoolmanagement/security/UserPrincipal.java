package com.schoolmanagement.security;

import com.schoolmanagement.iam.user.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The authenticated caller, as Spring Security sees them.
 *
 * <p>Carries both the permissions used for authorisation and the
 * {@code schoolId} that Phase 4 uses as the tenant boundary.
 *
 * <p><strong>Holds no password.</strong> {@link #getPassword()} returns null
 * deliberately: the credential is checked once during login and there is no
 * reason to keep it in the security context for the life of the request.
 */
public class UserPrincipal implements UserDetails {

    /**
     * Prefix Spring Security expects on role authorities.
     *
     * <p>{@code hasRole('X')} looks for an authority named {@code ROLE_X},
     * while {@code hasAuthority('X')} looks for exactly {@code X}. Both role
     * and permission authorities are published so either check works, though
     * endpoints should use permissions.
     */
    public static final String ROLE_PREFIX = "ROLE_";

    private final Long id;
    private final UUID uuid;
    private final String email;
    private final Long schoolId;
    private final Set<String> roles;
    private final Set<String> permissions;
    private final boolean enabled;
    private final boolean accountNonLocked;
    private final boolean mustChangePassword;
    /** "Admin of" one campus (2026-12-01); null for all campuses. See {@link CampusLock}. */
    private final Long campusId;

    private UserPrincipal(Long id, UUID uuid, String email, Long schoolId,
                          Set<String> roles, Set<String> permissions,
                          boolean enabled, boolean accountNonLocked, boolean mustChangePassword, Long campusId) {
        this.id = id;
        this.uuid = uuid;
        this.email = email;
        this.schoolId = schoolId;
        this.roles = roles;
        this.permissions = permissions;
        this.enabled = enabled;
        this.accountNonLocked = accountNonLocked;
        this.mustChangePassword = mustChangePassword;
        this.campusId = campusId;
    }

    public static UserPrincipal from(User user) {
        return from(user, user.permissionCodes());
    }

    /** With the permissions the person really has now: a school admin's are cut to what the principal switched on. */
    public static UserPrincipal from(User user, Set<String> permissions) {
        return from(user, permissions, null);
    }

    /** And the campus a branch admin is limited to (null for all campuses). */
    public static UserPrincipal from(User user, Set<String> permissions, Long campusId) {
        return new UserPrincipal(
                user.getId(),
                user.getUuid(),
                user.getEmail(),
                user.getSchoolId(),
                user.roleCodes(),
                permissions,
                user.getStatus().permitsLogin(),
                !user.isLockedOut(),
                user.isMustChangePassword(),
                campusId);
    }

    public Long getCampusId() {
        return campusId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Stream.concat(
                        roles.stream().map(role -> ROLE_PREFIX + role),
                        permissions.stream())
                .map(SimpleGrantedAuthority::new)
                .map(GrantedAuthority.class::cast)
                .toList();
    }

    /** Always null: the credential is not retained after authentication. */
    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return accountNonLocked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    public Long getId() {
        return id;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getEmail() {
        return email;
    }

    /** The tenant this caller belongs to. Null for platform operators. */
    public Long getSchoolId() {
        return schoolId;
    }

    public boolean isPlatformUser() {
        return schoolId == null;
    }

    public Set<String> getRoles() {
        return roles;
    }

    public Set<String> getPermissions() {
        return permissions;
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public List<String> rolesAsList() {
        return List.copyOf(roles);
    }

    @Override
    public String toString() {
        return "UserPrincipal{id=%s, email='%s', schoolId=%s}".formatted(id, email, schoolId);
    }
}

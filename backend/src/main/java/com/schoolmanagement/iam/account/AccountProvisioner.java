package com.schoolmanagement.iam.account;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Objects;

/**
 * Creates sign-in accounts, and grants roles to existing ones.
 *
 * <p>The one place in the school's side of the system that does either.
 * Staff hiring and portal provisioning both come through here, so the rules
 * that stop a request from escalating its own privileges are written once:
 *
 * <ul>
 *   <li><strong>The role is checked against the caller's
 *       {@link RoleAllowList}</strong>, never looked up blindly. Without that
 *       a school administrator could pass {@code SUPER_ADMIN} and mint
 *       themselves a platform operator -- a privilege escalation from one
 *       string in a request body.</li>
 *   <li><strong>Only system roles are granted.</strong> A role a school made
 *       with the same code is not what the allow-list means.</li>
 *   <li><strong>The account belongs to the caller's school</strong>, taken
 *       from the tenant context and never from the request.</li>
 *   <li><strong>An administrator-chosen password is a shared secret</strong>,
 *       so every account created here must change it before doing anything
 *       else.</li>
 * </ul>
 *
 * <p>{@code MANDATORY}: provisioning is always one step of a larger change --
 * a hire, a guardian link -- and must commit or roll back with it. Called
 * outside a transaction it fails rather than leaving an orphan account.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AccountProvisioner {

    private static final Logger log = LoggerFactory.getLogger(AccountProvisioner.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountProvisioner(UserRepository userRepository,
                              RoleRepository roleRepository,
                              PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Creates an account in the caller's school holding one role.
     *
     * @param allowList       the roles the calling path may grant
     * @param roleCode        the role requested
     * @param email           the sign-in email; unique within the school
     * @param initialPassword chosen by the administrator; replaced on first use
     * @return the saved account, flagged to change its password
     */
    public User createAccount(RoleAllowList allowList, String roleCode, String email,
                              String initialPassword, String firstName, String lastName) {
        Long schoolId = TenantContext.require();
        Role role = grantableRole(allowList, roleCode);
        String normalised = email.toLowerCase(Locale.ROOT);

        if (userRepository.findByEmailAndSchoolId(normalised, schoolId).isPresent()) {
            throw DuplicateResourceException.of("User", "email", normalised);
        }

        // The account carries the person's real name: it is the same person,
        // not a separate identity, and "imran" scraped from an email address
        // is what ends up printed on an audit log.
        User user = new User(schoolId, normalised,
                passwordEncoder.encode(initialPassword), firstName, lastName);
        user.addRole(role);
        user.setMustChangePassword(true);

        User saved = userRepository.save(user);
        // The id only: neither the password nor the email. Production keeps
        // INFO, and an email per line turned the log into a list of parents'
        // and staff members' addresses (security review pass 2, finding 7).
        log.info("Created login for user {} with role {} ({} path)", saved.getId(), roleCode, allowList);
        return saved;
    }

    /**
     * A login with no email and no password, for a parent or student who
     * signs in with a code sent to their phone (V38). The password hash is
     * of random bytes nobody ever sees, so no password can open it; the
     * phone it signs in with comes from the guardian or student it is linked
     * to, by the database's own trigger.
     */
    public User createPhoneAccount(RoleAllowList allowList, String roleCode, String firstName, String lastName) {
        Long schoolId = TenantContext.require();
        Role role = grantableRole(allowList, roleCode);
        byte[] unusable = new byte[32];
        new java.security.SecureRandom().nextBytes(unusable);
        User user = new User(schoolId, null,
                passwordEncoder.encode(java.util.HexFormat.of().formatHex(unusable)), firstName, lastName);
        user.addRole(role);
        User saved = userRepository.save(user);
        log.info("Created phone-only login for user {} with role {} ({} path)", saved.getId(), roleCode, allowList);
        return saved;
    }

    /**
     * Adds a role to an account that already exists in the caller's school.
     *
     * <p>How a teacher who is also a parent ends up with one login holding
     * both roles. The password is theirs and is left alone.
     */
    public User grantRole(RoleAllowList allowList, User user, String roleCode) {
        Long schoolId = TenantContext.require();
        Role role = grantableRole(allowList, roleCode);

        // users is not tenant-aware, so nothing else would stop an account
        // from another school being handed in.
        if (!Objects.equals(user.getSchoolId(), schoolId)) {
            throw new ResourceNotFoundException("Account not found");
        }

        user.addRole(role);
        User saved = userRepository.save(user);
        log.info("Granted role {} to user {} ({} path)", roleCode, saved.getId(), allowList);
        return saved;
    }

    private Role grantableRole(RoleAllowList allowList, String roleCode) {
        if (!allowList.permits(roleCode)) {
            throw new BusinessRuleException("That role cannot be granted");
        }
        return roleRepository.findSystemRoleByCode(roleCode)
                .orElseThrow(() -> ResourceNotFoundException.of("Role", roleCode));
    }
}

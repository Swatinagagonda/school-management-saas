package com.schoolmanagement.security;

import com.schoolmanagement.iam.access.AdminAccessService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;

/**
 * Loads the authenticated user for a request and turns them into a
 * {@link UserPrincipal}.
 *
 * <p><strong>Why this is a separate bean rather than a method on the filter.</strong>
 * Putting {@code @Transactional} on a filter makes Spring wrap it in a CGLIB
 * proxy, and CGLIB creates that proxy without running any constructor. Every
 * field initialised inline in the superclass is therefore null -- including
 * {@code GenericFilterBean.logger}, which Tomcat touches during filter
 * initialisation. The result is a null-pointer exception at startup that says
 * nothing about transactions. Keeping the transactional work in an ordinary
 * service leaves the filter unproxied.
 */
@Service
public class AuthenticatedUserLoader {

    private static final Logger log = LoggerFactory.getLogger(AuthenticatedUserLoader.class);

    private final UserRepository userRepository;
    private final StudentAccountStanding studentAccountStanding;
    private final AdminAccessService adminAccess;

    public AuthenticatedUserLoader(UserRepository userRepository,
                                   StudentAccountStanding studentAccountStanding,
                                   AdminAccessService adminAccess) {
        this.adminAccess = adminAccess;
        this.userRepository = userRepository;
        this.studentAccountStanding = studentAccountStanding;
    }

    /**
     * Loads the user named by a verified token and re-checks that they may
     * still authenticate.
     *
     * <p>The re-check matters: a token stays cryptographically valid until it
     * expires, so without this an account suspended two minutes ago would keep
     * working for another thirteen.
     *
     * <p>Called by {@link com.schoolmanagement.security.jwt.JwtAuthenticationFilter}
     * with the token's school already set as the tenant, so this transaction
     * begins with it published to PostgreSQL and the student check below can
     * see the school's own rows. The tenant is still cross-checked against the
     * user; a token naming the wrong school is refused here, as before.
     *
     * @param userId        the {@code uid} claim from an already-verified token
     * @param tokenSchoolId the {@code sid} claim, which must still match
     * @return the principal, or empty if the token must not be honoured
     */
    @Transactional(readOnly = true)
    public Optional<UserPrincipal> load(Long userId, Long tokenSchoolId) {
        Optional<User> maybeUser = userRepository.findByIdWithRolesAndPermissions(userId);

        if (maybeUser.isEmpty()) {
            log.debug("Token referenced a user that no longer exists");
            return Optional.empty();
        }

        User user = maybeUser.get();

        if (!user.canAuthenticate()) {
            log.debug("Rejected token for user {} in state {}", user.getId(), user.getStatus());
            return Optional.empty();
        }

        // Defence in depth: the tenant in the token must still match the
        // user's tenant. A mismatch means a forged token or a moved user, and
        // neither may be honoured.
        if (!Objects.equals(tokenSchoolId, user.getSchoolId())) {
            log.warn("Token school id did not match user {} - rejecting", user.getId());
            return Optional.empty();
        }

        // A student's login lasts only while they are at the school.
        if (!studentAccountStanding.permits(user)) {
            log.debug("Rejected token for user {}: no current student behind this login", user.getId());
            return Optional.empty();
        }

        // A school admin has only what the principal has switched on (2026-11-30), and a branch admin only their
        // campus (2026-12-01), both read fresh on every request.
        AdminAccessService.Access access = adminAccess.access(user);
        return Optional.of(UserPrincipal.from(user, access.permissions(), access.campusId()));
    }
}

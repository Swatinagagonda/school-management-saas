package com.schoolmanagement.iam.auth;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.platform.school.School;
import jakarta.persistence.EntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * "Try the demo school" without a password (owner, 2026-11-09).
 *
 * <p>A visitor picks Principal, Teacher or Parent and is signed in to that
 * account of the newest demo copy that is fully built (V59); a copy still
 * being built is never opened, so a failed build leaves the last one live. It can only ever open a demo account:
 * the school is looked up by its demo mark (which never changes, V58), the
 * account must belong to that school, and both are checked again just before
 * the tokens are made. A real school, Demo Valley included, is never a
 * candidate. The demo school is read-only for everyone signed in this way
 * ({@code ReadOnlyInterceptor}). Rate-limited in the controller.
 */
@Service
public class DemoSignInService {

    /** The three doors on the main page, and the role each one opens. */
    public enum DemoRole {
        PRINCIPAL("PRINCIPAL"),
        TEACHER("TEACHER"),
        PARENT("PARENT");

        private final String roleCode;

        DemoRole(String roleCode) {
            this.roleCode = roleCode;
        }

        public String roleCode() {
            return roleCode;
        }
    }

    /** Roles a demo visitor is never given, whatever the demo account holds. */
    private static final Set<String> NEVER = Set.of("SCHOOL_ADMIN", "SUPER_ADMIN");

    private final EntityManager em;
    private final AuthService auth;

    public DemoSignInService(EntityManager em, AuthService auth) {
        this.em = em;
        this.auth = auth;
    }

    @Transactional(noRollbackFor = AuthService.AuthenticationFailedException.class)
    public LoginResponse signIn(DemoRole role, String ipAddress, String userAgent) {
        School school = em.createQuery("select s from School s where s.demo = true and s.status = 'ACTIVE'"
                        + " and s.demoReadyAt is not null order by s.demoReadyAt desc, s.demoNumber desc", School.class)
                .setMaxResults(1)
                .getResultList().stream().findFirst()
                .orElseThrow(DemoNotReadyException::new);

        List<User> accounts = em.createQuery("select distinct u from User u join u.roles r"
                        + " where u.schoolId = :school and r.code = :code"
                        + " order by u.id", User.class)
                .setParameter("school", school.getId())
                .setParameter("code", role.roleCode())
                .getResultList();
        User user = accounts.stream()
                .filter(u -> u.roleCodes().stream().noneMatch(NEVER::contains))
                .findFirst()
                .orElseThrow(DemoNotReadyException::new);

        // Checked again, right before signing in: a demo school, and its own account.
        School own = em.find(School.class, user.getSchoolId());
        if (own == null || !own.isDemo() || own.getDemoReadyAt() == null || !Objects.equals(own.getId(), school.getId()) || user.isPlatformUser()) {
            throw new DemoNotReadyException();
        }
        return auth.completeSignIn(user, ipAddress, userAgent);
    }

    /** No demo school yet (before the first nightly build), or it has no such account. */
    public static class DemoNotReadyException extends ApiException {
        public DemoNotReadyException() {
            super(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.RESOURCE_NOT_FOUND,
                    "The demo school is being prepared. Please try again in a few minutes.");
        }
    }
}

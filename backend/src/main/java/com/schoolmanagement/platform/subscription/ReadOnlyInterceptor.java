package com.schoolmanagement.platform.subscription;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Read-only mode, on the server (owner, 2026-11-07). When a school's plan has
 * ended and the grace days have passed, every request that would change
 * something is refused; reading and downloading go on as before, and data is
 * never deleted. Signing in and out, and changing one's own password, stay
 * open. The Super Admin (no school) is never affected.
 */
@Component
public class ReadOnlyInterceptor implements HandlerInterceptor {

    private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");
    /** Parents and students sign in to the portal; they did not buy the plan, so they are not told to renew. */
    private static final Set<String> PORTAL_ROLES = Set.of("PARENT", "STUDENT");
    static final String PORTAL_MESSAGE = "The school's account is temporarily read-only. Please contact the school.";
    static final String DEMO_MESSAGE = "This is the demo school: you can look around, but not save.";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final CurrentUser currentUser;
    private final SchoolRepository schools;
    private final SubscriptionGate gate;

    public ReadOnlyInterceptor(CurrentUser currentUser, SchoolRepository schools, SubscriptionGate gate) {
        this.currentUser = currentUser;
        this.schools = schools;
        this.gate = gate;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (READS.contains(request.getMethod())) {
            return true;
        }
        // The demo check comes before the sign-in and QR exemptions below
        // (2026-11-13): those let a demo visitor change the demo principal's
        // password and record a QR check-in. In the demo only signing in,
        // signing out and refreshing pass (demoExempt).
        Optional<UserPrincipal> principal = currentUser.principal();
        if (principal.isEmpty() || principal.get().isPlatformUser() || principal.get().getSchoolId() == null) {
            return true;
        }
        boolean portalOnly = !principal.get().getRoles().isEmpty()
                && PORTAL_ROLES.containsAll(principal.get().getRoles());
        schools.findById(principal.get().getSchoolId()).ifPresent(school -> {
            if (school.isDemo()) {
                // While a copy is being built only the builder holds a sign-in for it
                // (the demo door opens ready copies only), so its saves go through.
                if (school.isDemoBeingBuilt()) {
                    return;
                }
                if (!demoExempt(request.getRequestURI())) {
                    throw new ReadOnlyException(DEMO_MESSAGE);
                }
                return;
            }
            if (exempt(request.getRequestURI())) {
                return;
            }
            SubscriptionState state = gate.stateOf(school);
            if (state.phase() == SubscriptionState.Phase.READ_ONLY) {
                if (portalOnly) {
                    throw new ReadOnlyException(PORTAL_MESSAGE);
                }
                throw new ReadOnlyException(("Your plan ended on %s, so the school is read-only: you can view and download "
                        + "everything, but not add or change anything. Contact us to renew.")
                        .formatted(state.endsOn() == null ? "its end date" : DAY.format(state.endsOn())));
            }
        });
        return true;
    }

    /** Signing in and out, and one's own password: never blocked. */
    static boolean exempt(String uri) {
        return uri.startsWith("/api/v1/auth/") || uri.endsWith("/staff-cards/check");
    }

    /**
     * The demo school (owner, 2026-11-09): only signing in and out. Its
     * password cannot be changed or reset, and nothing else is saved.
     */
    static boolean demoExempt(String uri) {
        return uri.equals("/api/v1/auth/logout") || uri.equals("/api/v1/auth/refresh")
                || uri.equals("/api/v1/auth/login") || uri.equals("/api/v1/auth/demo");
    }

    /** 403 with its own code, so the app can say why plainly. */
    public static class ReadOnlyException extends ApiException {
        public ReadOnlyException(String message) {
            super(HttpStatus.FORBIDDEN, ErrorCode.SCHOOL_READ_ONLY, message);
        }
    }
}

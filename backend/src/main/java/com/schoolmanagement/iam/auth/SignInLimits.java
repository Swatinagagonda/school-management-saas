package com.schoolmanagement.iam.auth;

import com.schoolmanagement.common.error.TooManyRequestsException;
import com.schoolmanagement.finance.online.PublicRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Per-address limits on the sign-in endpoints (security review pass 2,
 * finding 2). The lockout is per account, so one password tried across many
 * emails was unlimited, and every wrong attempt costs a BCrypt check.
 *
 * <p>Sign-in and token refresh count only <em>failures</em>: a whole school
 * signs in from one internet connection at 8 am, and none of that is
 * counted. Requesting and using a reset link, and registering a school, are
 * rare, so every request counts.
 *
 * <p>The address is the connection's own ({@code getRemoteAddr}), never
 * {@code X-Forwarded-For}, which the caller writes. Behind a proxy, Tomcat
 * sets it from that header only for the proxies in {@code TRUSTED_PROXIES}.
 */
@Component
public class SignInLimits {

    private final PublicRateLimiter limiter;
    private final int failuresPerMinute;
    private final int resetsPerMinute;
    private final int registrationsPerMinute;
    private final int registrationsPerDay;
    private final int phoneCodesPerMinute;
    private final int demoPerMinute;
    private final int demoPerDay;

    public SignInLimits(PublicRateLimiter limiter,
                        @Value("${app.security.rate-limits.sign-in-failures-per-minute:10}") int failuresPerMinute,
                        @Value("${app.security.rate-limits.password-reset-per-minute:5}") int resetsPerMinute,
                        @Value("${app.security.rate-limits.register-school-per-minute:3}") int registrationsPerMinute,
                        @Value("${app.security.rate-limits.register-school-per-day:10}") int registrationsPerDay,
                        @Value("${app.security.rate-limits.phone-codes-per-minute:5}") int phoneCodesPerMinute,
                        @Value("${app.security.rate-limits.demo-sign-in-per-minute:10}") int demoPerMinute,
                        @Value("${app.security.rate-limits.demo-sign-in-per-day:60}") int demoPerDay) {
        this.limiter = limiter;
        this.failuresPerMinute = failuresPerMinute;
        this.resetsPerMinute = resetsPerMinute;
        this.registrationsPerMinute = registrationsPerMinute;
        this.registrationsPerDay = registrationsPerDay;
        this.phoneCodesPerMinute = phoneCodesPerMinute;
        this.demoPerMinute = demoPerMinute;
        this.demoPerDay = demoPerDay;
    }

    /**
     * Runs a sign-in or refresh, refused when this address has failed too
     * often this minute. A refused credential counts; anything else does not.
     */
    public <T> T failuresLimited(String bucket, HttpServletRequest request, Supplier<T> work) {
        String address = request.getRemoteAddr();
        if (limiter.exceeded(bucket, address, failuresPerMinute)) {
            throw TooManyRequestsException.slowDown();
        }
        try {
            return work.get();
        } catch (AuthService.AuthenticationFailedException failed) {
            limiter.recordFailure(bucket, address);
            throw failed;
        }
    }

    /** Asking for a phone sign-in code, whatever the number: on top of each number's own limits. */
    public void phoneCode(HttpServletRequest request) {
        count("phone-code", request, phoneCodesPerMinute);
    }

    /** Asking for, or using, a reset link. */
    public void passwordReset(String bucket, HttpServletRequest request) {
        count(bucket, request, resetsPerMinute);
    }

    /**
     * Registering a school: a few a minute, and a cap a day (before-launch
     * list, item 6), so one address cannot fill the platform with schools.
     */
    public void registration(HttpServletRequest request) {
        count("register-school", request, registrationsPerMinute);
        if (!limiter.allowToday("register-school", request.getRemoteAddr(), registrationsPerDay)) {
            throw new TooManyRequestsException("Too many schools registered from this connection today. Please try again tomorrow.");
        }
    }

    /** The passwordless demo door (owner, 2026-11-09): every call counts, per connection, a minute and a day. */
    public void demoSignIn(HttpServletRequest request) {
        count("demo-sign-in", request, demoPerMinute);
        if (!limiter.allowToday("demo-sign-in", request.getRemoteAddr(), demoPerDay)) {
            throw new TooManyRequestsException("Too many demo sign-ins from this connection today. Please try again tomorrow.");
        }
    }

    private void count(String bucket, HttpServletRequest request, int perMinute) {
        if (!limiter.allow(bucket, request.getRemoteAddr(), perMinute)) {
            throw TooManyRequestsException.slowDown();
        }
    }
}

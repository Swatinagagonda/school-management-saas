package com.schoolmanagement.iam.phone;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Typed binding for {@code app.phone-sign-in.*}.
 *
 * @param codeTtl          how long a code works
 * @param maxAttempts      wrong codes before the code is used up
 * @param per15Minutes     codes one number can be sent in fifteen minutes
 * @param perDay           codes one number can be sent in a day
 * @param testMode         no SMS provider yet: the code goes to the log, and
 *                         back to the sign-in page, so the flow can be tried.
 *                         Local development and the tests ONLY: anyone could
 *                         sign in as any parent. The server refuses to start
 *                         with it on under any other profile.
 */
@ConfigurationProperties(prefix = "app.phone-sign-in")
public record PhoneSignInProperties(
        Duration codeTtl,
        Integer maxAttempts,
        Integer per15Minutes,
        Integer perDay,
        boolean testMode
) {

    public PhoneSignInProperties {
        codeTtl = codeTtl == null ? Duration.ofMinutes(5) : codeTtl;
        maxAttempts = maxAttempts == null ? 5 : maxAttempts;
        per15Minutes = per15Minutes == null ? 3 : per15Minutes;
        perDay = perDay == null ? 10 : perDay;
    }
}

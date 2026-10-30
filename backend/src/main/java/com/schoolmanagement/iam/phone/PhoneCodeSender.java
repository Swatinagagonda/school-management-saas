package com.schoolmanagement.iam.phone;

import com.schoolmanagement.messaging.MobileNumber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Sends a sign-in code to a phone.
 *
 * <p>No SMS provider is chosen yet (owner decision 2026-10-30); Indian SMS
 * also needs DLT registration before it can go live. Until then, in test
 * mode, the code is written to the log; otherwise nothing is sent and the
 * log says so once, at startup.
 */
@Component
public class PhoneCodeSender {

    private static final Logger log = LoggerFactory.getLogger(PhoneCodeSender.class);

    private final PhoneSignInProperties properties;
    private final Environment environment;

    public PhoneCodeSender(PhoneSignInProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
        // A logged code is a way into any parent's account: never outside a
        // developer's machine and the tests.
        if (properties.testMode() && !environment.acceptsProfiles(Profiles.of("local", "test"))) {
            throw new IllegalStateException(
                    "app.phone-sign-in.test-mode is on outside the local and test profiles. Turn it off.");
        }
    }

    /** @param to the number as E.164, "+919845011111" */
    public void send(String to, String code) {
        if (properties.testMode()) {
            log.warn("PHONE SIGN-IN CODE for {}: {} (test mode, no SMS is sent)", MobileNumber.mask(to), code);
        } else {
            log.warn("Phone sign-in code asked for {}, but no SMS provider is configured; nothing was sent",
                    MobileNumber.mask(to));
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    void announce() {
        if (properties.testMode()) {
            log.warn("Phone sign-in is in TEST MODE: codes are printed to this log (search for "
                    + "\"PHONE SIGN-IN CODE\") and shown on the sign-in page. No SMS is sent. Local development only.");
        } else {
            log.warn("No SMS provider is configured: phone sign-in codes cannot be sent. "
                    + "Parents and students can still sign in with email and password.");
        }
    }

    boolean testMode() {
        return properties.testMode();
    }
}

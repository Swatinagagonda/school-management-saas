package com.schoolmanagement.iam.password;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends reset links by SMTP when email is configured, and otherwise says so
 * in the log.
 *
 * <p>Email counts as configured when Spring has a mail sender (it creates one
 * once {@code spring.mail.host} is set) AND {@code app.password-reset.mail-from}
 * is set. Until then no link leaves the server: the request still succeeds
 * from the user's side (the page never reveals whether an account exists),
 * and the school office's reset remains the way back in.
 *
 * <p>{@code app.password-reset.log-links} writes the link itself to the log,
 * so the flow can be exercised on a developer's machine. It is off by
 * default and switched on only in the local profile.
 */
@Component
public class DefaultPasswordResetMailer implements PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(DefaultPasswordResetMailer.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final PasswordResetProperties properties;

    public DefaultPasswordResetMailer(ObjectProvider<JavaMailSender> mailSender,
                                      PasswordResetProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void send(ResetMail mail) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender != null && properties.emailConfigured()) {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.mailFrom());
            message.setTo(mail.to());
            message.setSubject("Reset your password" + (mail.schoolName() == null ? "" : " for " + mail.schoolName()));
            message.setText(body(mail));
            sender.send(message);
            log.info("Password reset link emailed to user {}", mail.userId());
            return;
        }

        if (properties.logLinks()) {
            // The address is masked: enough to tell whose link it is, not
            // enough to put a full address in the log.
            log.warn("PASSWORD RESET LINK for user {} ({}), local development only, email is not configured: {}",
                    mail.userId(), mask(mail.to()), mail.link());
        } else {
            log.warn("Password reset requested for user {}, but email is not configured "
                    + "(set spring.mail.host and app.password-reset.mail-from); no link was sent", mail.userId());
        }
    }

    /** Says once, at startup, where reset links will go, so nobody waits for an email that cannot come. */
    @EventListener(ApplicationReadyEvent.class)
    void announce() {
        if (mailSender.getIfAvailable() != null && properties.emailConfigured()) {
            log.info("Password reset links will be emailed from {}", properties.mailFrom());
        } else if (properties.logLinks()) {
            log.warn("Email is not configured: password reset links will be printed to this log "
                    + "(search for \"PASSWORD RESET LINK\"). Local development only.");
        } else {
            log.warn("Email is not configured (set spring.mail.host and app.password-reset.mail-from): "
                    + "\"Forgot password\" will send no links; the school office's reset still works.");
        }
    }

    /** {@code sara.rahman@home.test} becomes {@code s***n@home.test}. */
    static String mask(String email) {
        int at = email.lastIndexOf('@');
        if (at <= 0) {
            return "***";
        }
        String local = email.substring(0, at);
        String kept = local.length() <= 2
                ? local.charAt(0) + "***"
                : local.charAt(0) + "***" + local.charAt(local.length() - 1);
        return kept + email.substring(at);
    }

    private static String body(ResetMail mail) {
        String account = mail.schoolName() == null ? "your account" : "your " + mail.schoolName() + " account";
        return """
                Hello %s,

                Someone asked to reset the password for %s. To choose a new password, open this link:

                %s

                The link works once and expires in %d minutes.

                If you did not ask for this, you can ignore this email. Your password has not changed.
                """.formatted(mail.firstName(), account, mail.link(), mail.validFor());
    }
}

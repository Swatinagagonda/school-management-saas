package com.schoolmanagement.iam.password;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * Where a reset link goes: by email when configured, to the log in local
 * development, and nowhere otherwise.
 */
@ExtendWith(OutputCaptureExtension.class)
class DefaultPasswordResetMailerTest {

    private static final String LINK = "http://localhost:5173/reset-password#token=abcDEF123";
    private static final PasswordResetMailer.ResetMail MAIL = new PasswordResetMailer.ResetMail(
            7L, "sara.rahman@home.test", "Sara", "Green Valley", LINK, 30);

    private static PasswordResetProperties properties(String mailFrom, boolean logLinks) {
        return new PasswordResetProperties(Duration.ofMinutes(30), null, mailFrom, logLinks, null, null);
    }

    private static DefaultPasswordResetMailer mailer(JavaMailSender sender, PasswordResetProperties properties) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (sender != null) {
            beans.addBean("mailSender", sender);
        }
        return new DefaultPasswordResetMailer(beans.getBeanProvider(JavaMailSender.class), properties);
    }

    @Test
    void localDevelopmentPrintsAFindableLinkWithAMaskedAddress(CapturedOutput output) {
        DefaultPasswordResetMailer mailer = mailer(null, properties("", true));
        mailer.announce();
        mailer.send(MAIL);

        assertThat(output).contains("search for \"PASSWORD RESET LINK\"");
        assertThat(output).contains("PASSWORD RESET LINK for user 7 (s***n@home.test)");
        assertThat(output).contains(LINK);
        assertThat(output).doesNotContain("sara.rahman@home.test");
    }

    @Test
    void withoutLogLinksTheLinkNeverReachesTheLog(CapturedOutput output) {
        DefaultPasswordResetMailer mailer = mailer(null, properties("", false));
        mailer.announce();
        mailer.send(MAIL);

        assertThat(output).contains("will send no links");
        assertThat(output).contains("no link was sent");
        assertThat(output).doesNotContain("abcDEF123");
    }

    @Test
    void configuredEmailIsSentAndNotLogged(CapturedOutput output) {
        JavaMailSender sender = mock(JavaMailSender.class);
        DefaultPasswordResetMailer mailer = mailer(sender, properties("no-reply@school.test", true));
        mailer.announce();
        mailer.send(MAIL);

        verify(sender).send(any(SimpleMailMessage.class));
        assertThat(output).contains("emailed from no-reply@school.test");
        assertThat(output).doesNotContain("abcDEF123");
    }

    @Test
    void masksAddresses() {
        assertThat(DefaultPasswordResetMailer.mask("kushnoore@gmail.com")).isEqualTo("k***e@gmail.com");
        assertThat(DefaultPasswordResetMailer.mask("ab@x.test")).isEqualTo("a***@x.test");
        assertThat(DefaultPasswordResetMailer.mask("a@x.test")).isEqualTo("a***@x.test");
        assertThat(DefaultPasswordResetMailer.mask("not-an-address")).isEqualTo("***");
    }
}

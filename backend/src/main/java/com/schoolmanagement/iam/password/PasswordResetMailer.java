package com.schoolmanagement.iam.password;

/**
 * Delivers a password-reset link to its owner.
 *
 * <p>An interface so the service does not care how mail leaves the building,
 * and so tests can capture the link instead of sending it.
 */
public interface PasswordResetMailer {

    /**
     * @param userId     for the log only; the address is not logged
     * @param to         the account's email address
     * @param firstName  for the greeting
     * @param schoolName which account this is, when one address has several
     * @param link       the one-time link, token included
     * @param validFor   minutes until it stops working
     */
    record ResetMail(Long userId, String to, String firstName, String schoolName, String link, long validFor) {
    }

    void send(ResetMail mail);
}

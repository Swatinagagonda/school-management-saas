package com.schoolmanagement.portal.account.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Giving a guardian a portal login.
 *
 * <p>There is no role in this request, on purpose: the endpoint decides the
 * role, so there is nothing here a caller could change into
 * {@code SCHOOL_ADMIN}. The same goes for the school, which comes from the
 * caller's token.
 *
 * <p>Two shapes:
 *
 * <ul>
 *   <li><strong>A new login</strong> -- an email not yet used in this school,
 *       and an initial password the guardian must replace when they first
 *       sign in.</li>
 *   <li><strong>A phone-only login</strong> ({@code phoneOnly}) -- no email and
 *       no password: the parent signs in with a code sent to the guardian's
 *       mobile (V38, owner decision 2026-10-30).</li>
 *   <li><strong>The guardian's existing staff login</strong>
 *       ({@code linkExistingAccount}) -- a teacher whose child is at the
 *       school keeps one account holding both roles (D2). No password: the
 *       account's password is its owner's and is left alone.</li>
 * </ul>
 *
 * <p>Neither shape turns on access to any child. That is a separate decision,
 * made per child.
 */
public record CreateParentAccountRequest(

        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String initialPassword,

        /** Optional; absent means a new login. */
        Boolean linkExistingAccount,

        /** Optional; true means a login that signs in by phone only. */
        Boolean phoneOnly
) {

    /** A new login with an email, or a shared staff login: the shapes from before phone-only logins. */
    public CreateParentAccountRequest(String email, String initialPassword, Boolean linkExistingAccount) {
        this(email, initialPassword, linkExistingAccount, null);
    }

    /** A login with no email and no password, signing in by phone. */
    public static CreateParentAccountRequest byPhone() {
        return new CreateParentAccountRequest(null, null, null, true);
    }

    /** A login with no email and no password, signing in by phone. */
    @JsonIgnore
    public boolean signsInByPhone() {
        return Boolean.TRUE.equals(phoneOnly);
    }

    /** An email for a new or shared login; none for a phone-only one. */
    @JsonIgnore
    @AssertTrue(message = "Enter an email, or choose sign-in by phone")
    public boolean isEmailConsistentWithMode() {
        boolean hasEmail = email != null && !email.isBlank();
        return signsInByPhone() ? !hasEmail && !sharesExistingAccount() : hasEmail;
    }

    /** Whether this shares an existing staff login rather than creating one. */
    @JsonIgnore
    public boolean sharesExistingAccount() {
        return Boolean.TRUE.equals(linkExistingAccount);
    }

    /**
     * A new login needs a password; an existing one must not be sent one.
     *
     * <p>{@code @JsonIgnore} keeps Jackson from treating this method as a
     * property of the request.
     */
    @JsonIgnore
    @AssertTrue(message = "Set an initial password for a new login, and none when linking an existing account")
    public boolean isPasswordConsistentWithMode() {
        boolean hasPassword = initialPassword != null && !initialPassword.isBlank();
        return hasPassword == (!sharesExistingAccount() && !signsInByPhone());
    }
}

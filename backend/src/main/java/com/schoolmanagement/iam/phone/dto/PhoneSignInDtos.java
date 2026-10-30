package com.schoolmanagement.iam.phone.dto;

import com.schoolmanagement.iam.auth.dto.LoginResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** The three steps of signing in with a phone: send a code, check it, and (sometimes) choose a login. */
public final class PhoneSignInDtos {

    private PhoneSignInDtos() {
    }

    public record SendCodeRequest(
            @NotBlank(message = "Enter your mobile number")
            @Size(max = 30) String phone) {
    }

    /**
     * Always the same message, whether or not the number has a login.
     *
     * @param testCode the code itself, in test mode only (no SMS provider yet); otherwise absent
     */
    public record SendCodeResponse(String message, String testCode) {
    }

    public record VerifyCodeRequest(
            @NotBlank(message = "Enter your mobile number")
            @Size(max = 30) String phone,
            @NotBlank(message = "Enter the 6-digit code")
            @Pattern(regexp = "[0-9]{6}", message = "The code is 6 digits") String code) {
    }

    /**
     * Either signed in, or -- when the number has more than one login -- a
     * list to choose from and a short-lived token that proves the code was right.
     */
    public record VerifyCodeResponse(LoginResponse signedIn, String choiceToken, List<AccountChoice> choices) {

        public static VerifyCodeResponse signedIn(LoginResponse login) {
            return new VerifyCodeResponse(login, null, null);
        }

        public static VerifyCodeResponse choose(String token, List<AccountChoice> choices) {
            return new VerifyCodeResponse(null, token, choices);
        }
    }

    /** One login the number belongs to: "Greenfield Public School · Lata Rao · Parent". */
    public record AccountChoice(UUID id, String schoolName, String name, String kind) {
    }

    public record ChooseAccountRequest(
            @NotBlank String choiceToken,
            @NotNull UUID accountId) {
    }
}

package com.schoolmanagement.iam.auth.dto;

/**
 * Issued on successful login or refresh.
 *
 * @param accessToken  short-lived signed JWT, sent as a Bearer header
 * @param refreshToken long-lived opaque token, exchanged for a new pair
 * @param expiresIn    access token lifetime in seconds
 */
public record LoginResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        AuthenticatedUserResponse user
) {
    public static LoginResponse of(String accessToken, String refreshToken,
                                   long expiresIn, AuthenticatedUserResponse user) {
        return new LoginResponse(accessToken, refreshToken, "Bearer", expiresIn, user);
    }
}

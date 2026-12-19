package com.donow.auth.dto;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn,
        AuthUserView user) {

    public static AuthResponse bearer(String accessToken, String refreshToken,
                                      long expiresIn, long refreshExpiresIn,
                                      AuthUserView user) {
        return new AuthResponse(accessToken, refreshToken, "Bearer", expiresIn, refreshExpiresIn, user);
    }
}

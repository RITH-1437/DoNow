package com.donow.auth.dto;

public record TokenPair(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn) {

    public static TokenPair bearer(String accessToken, String refreshToken,
                                   long expiresIn, long refreshExpiresIn) {
        return new TokenPair(accessToken, refreshToken, "Bearer", expiresIn, refreshExpiresIn);
    }
}

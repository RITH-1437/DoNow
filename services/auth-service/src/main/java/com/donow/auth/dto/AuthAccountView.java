package com.donow.auth.dto;

import com.donow.auth.entity.UserCredential;

import java.time.Instant;
import java.util.UUID;

public record AuthAccountView(
        UUID id,
        String email,
        String role,
        Instant createdAt,
        Instant lastLoginAt) {

    public static AuthAccountView from(UserCredential user) {
        return new AuthAccountView(user.getId(), user.getEmail(), user.getRole().name(),
                user.getCreatedAt(), user.getLastLoginAt());
    }
}

package com.donow.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.UUID;

/**
 * Payload for user-service {@code POST /internal/users} (best-effort profile sync).
 * {@code avatarUrl} is optional and omitted when null.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CreateUserProfileRequest(UUID userId, String email, String displayName, String role, String avatarUrl) {

    public CreateUserProfileRequest(UUID userId, String email, String displayName, String role) {
        this(userId, email, displayName, role, null);
    }
}

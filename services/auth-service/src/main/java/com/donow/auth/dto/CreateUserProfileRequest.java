package com.donow.auth.dto;

import java.util.UUID;

/**
 * Payload for user-service {@code POST /internal/users} (best-effort profile sync).
 */
public record CreateUserProfileRequest(UUID userId, String email, String displayName, String role) {
}

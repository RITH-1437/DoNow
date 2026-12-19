package com.donow.auth.security;

import java.util.UUID;

/**
 * Identity injected by the API gateway after JWT validation.
 */
public record AuthenticatedUser(UUID id, String email, String role) {
}
